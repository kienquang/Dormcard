package vn.kma.ktx.simulator;

import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.kma.ktx.gateway.CardException;
import dorm.card.StatusWords;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.access.AccessRepository;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.card.BlacklistService;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.wallet.LedgerService;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/**
 * The gia trong bo nho may chu, dung de thu va demo khi chua co the that. Di qua dung cac dich vu that (phat hanh, token,
 * so cai, cong). CHI bat khi ktx.simulator.enabled=true vi quan tri co the tu nap tien. Moi lan mot the; khoi dong lai
 * may chu thi mat the gia.
 */
@Service
@Order(50)
@ConditionalOnProperty(name = "ktx.simulator.enabled", havingValue = "true")
public class SimulatorService implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(SimulatorService.class);
    private static final String PIN = "123456";
    /** Truong ngay tren the dai toi da 8 byte. */
    private static final DateTimeFormatter CARD_DATE = DateTimeFormatter.ofPattern("ddMMyyyy");
    private static final long GATE_ID = 900001;
    private static final long CASHIER_ID = 900002;
    private static final int CARD_PHOTO_MAX_BYTES = 4096;

    /** cardBalance, cardCounter la gia tri tren the gia; may chu co the lech khi con bien nhan chua gui. */
    public record State(String cardId, String studentCode, String fullName, long cardBalance, long cardCounter,
            long serverBalance, long serverCounter, int serverState, boolean blacklisted, boolean needsReconciliation,
            int heldReceipts, int pinTries, int pukTries) {
    }

    private record Pending(Receipt receipt, Long invoiceId) {
    }

    private static final class Session {
        private final byte[] cardId;
        private final long studentId;
        private final SimulatedCard card;
        private final Deque<Pending> held = new ArrayDeque<>();
        private Pending last;
        private int gateSequence;

        private Session(byte[] cardId, long studentId, SimulatedCard card) {
            this.cardId = cardId;
            this.studentId = studentId;
            this.card = card;
        }
    }

    private final CardService cards;
    private final LedgerService ledger;
    private final AccessService access;
    private final BlacklistService blacklist;
    private final TerminalRepository terminals;
    private final BillingRepository billing;
    private final CardKeys keys;
    private final AuditTrail audit;
    private final SimulatorJournal journal;
    private final StudentRepository students;
    private final SecureRandom random = new SecureRandom();
    /** Cac the gia dang chay, theo ma the (hex); mat khi may chu khoi dong lai. */
    private final Map<String, Session> sessions = new LinkedHashMap<>();

    public SimulatorService(CardService cards, LedgerService ledger, AccessService access, BlacklistService blacklist,
            TerminalRepository terminals, BillingRepository billing, CardKeys keys, AuditTrail audit,
            SimulatorJournal journal, StudentRepository students) {
        this.cards = cards;
        this.ledger = ledger;
        this.access = access;
        this.blacklist = blacklist;
        this.terminals = terminals;
        this.billing = billing;
        this.keys = keys;
        this.audit = audit;
        this.journal = journal;
        this.students = students;
        LOG.warn("CHE DO GIA LAP THE DANG BAT: khong dung cho van hanh that");
    }

    @Override
    public void run(ApplicationArguments args) {
        restore();
    }

    /** Bo cac the dang giu trong bo nho roi dung lai tu nhat ky (giong luc khoi dong lai may chu). */
    public synchronized void reload() {
        sessions.clear();
        restore();
    }

    /**
     * Dung lai cac the gia tu nhat ky sau khi khoi dong lai may chu: chay lai dung cac thao tac da lam tren the. Bo qua
     * the da bi huy, khong con trong CSDL hoac co khoa khong khop (vi du da doi khoa phat hanh).
     */
    public synchronized void restore() {
        Map<String, List<SimulatorJournal.Entry>> byCard = new LinkedHashMap<>();
        try {
            for (SimulatorJournal.Entry entry : journal.readAll()) {
                byCard.computeIfAbsent(entry.card(), key -> new java.util.ArrayList<>()).add(entry);
            }
        } catch (RuntimeException e) {
            LOG.warn("Khong doc duoc nhat ky the gia lap: {}", e.getClass().getSimpleName());
            return;
        }
        for (Map.Entry<String, List<SimulatorJournal.Entry>> item : byCard.entrySet()) {
            try {
                Session restored = replay(item.getKey(), item.getValue());
                if (restored != null) {
                    sessions.put(item.getKey(), restored);
                    LOG.info("Da khoi phuc the gia lap {}", item.getKey());
                }
            } catch (RuntimeException e) {
                LOG.warn("Khong khoi phuc duoc the gia lap {}: {}", item.getKey(), e.getClass().getSimpleName());
            }
        }
    }

    /** null neu the da huy hoac khong dung duoc nua. */
    private Session replay(String cardHex, List<SimulatorJournal.Entry> entries) {
        SimulatorJournal.Entry first = entries.get(0);
        if (!"NEW".equals(first.op()) || first.studentId() == null) {
            return null;
        }
        byte[] id = Hex.bytes(cardHex);
        SimulatedCard card = newCard(id);
        for (SimulatorJournal.Entry entry : entries.subList(1, entries.size())) {
            switch (entry.op()) {
                case "PROFILE" -> card.writeProfile(new SimulatedCard.Profile(entry.values().get(0),
                        entry.values().get(1), entry.values().get(2), entry.values().get(3), entry.values().get(4),
                        entry.values().get(5)));
                case "TOPUP" -> replayTopup(card, id, entry);
                case "PAY" -> card.pay(entry.service(), entry.amount(), entry.timestamp(), CASHIER_ID, cashierKey());
                case "PHOTO" -> card.writePhoto(Base64.getDecoder().decode(entry.text()));
                case "WRONG_PIN" -> card.tryWrongPin();
                case "PIN_OK" -> card.verifyCurrentPin();
                case "CHANGE_PIN" -> card.changePin(entry.text());
                case "UNBLOCK" -> card.unblockWithPuk(entry.text());
                case "DESTROY" -> {
                    return null;
                }
                default -> LOG.warn("Bo qua thao tac nhat ky khong biet: {}", entry.op());
            }
        }
        Card server = cards.require(id);
        if (server.state() == Card.TERMINATED || !java.util.Arrays.equals(server.modulus(), card.publicKeyModulus())) {
            return null;
        }
        return new Session(id, first.studentId(), card);
    }

    private void replayTopup(SimulatedCard card, byte[] id, SimulatorJournal.Entry entry) {
        long next = card.read(CASHIER_ID, cashierKey()).counter() + 1;
        byte[] token = keys.signTopupToken(id, next, entry.amount(), 0, entry.timestamp(), CASHIER_ID);
        card.topup(entry.amount(), entry.timestamp(), token, CASHIER_ID, cashierKey());
    }

    /** null neu khong co the gia nao ung voi ma the nay. */
    public synchronized State state(String cardId) {
        Session found = findSession(cardId);
        return found == null ? null : stateOf(found);
    }

    /** Moi the gia dang chay, theo thu tu phat hanh. */
    public synchronized List<State> states() {
        return sessions.values().stream().map(this::stateOf).toList();
    }

    private State stateOf(Session found) {
        Card server = cards.require(found.cardId);
        SimulatedCard.Balance onCard = found.card.read(CASHIER_ID, cashierKey());
        SimulatedCard.Status status = found.card.status();
        return new State(server.cardId(), server.studentCode(), server.fullName(), onCard.amount(), onCard.counter(),
                server.balance(), server.lastCounter(), server.state(), server.blacklisted(),
                server.needsReconciliation(), found.held.size(), status.pinTries(), status.pukTries());
    }

    public synchronized String issue(String actor, long studentId) {
        ensureTerminal(actor, GATE_ID, TerminalRepository.GATE, "Cổng giả lập");
        ensureTerminal(actor, CASHIER_ID, TerminalRepository.CASHIER, "Quầy giả lập");
        byte[] id = new byte[8];
        random.nextBytes(id);
        cards.startIssuance(actor, studentId, id);
        SimulatedCard card = newCard(id);
        cards.signCertificate(actor, id, card.publicKeyModulus(), card.publicKeyExponent());
        cards.setState(actor, id, Card.ACTIVE, "Giả lập phát hành");
        Session created = new Session(id, studentId, card);
        sessions.put(Hex.of(id), created);
        journal.append(new SimulatorJournal.Entry(Hex.of(id), "NEW", studentId, null, null, null, null, null));
        applyProfile(created, profileOf(cards.require(id)));
        return "Đã phát hành thẻ " + Hex.of(id);
    }

    private SimulatedCard newCard(byte[] id) {
        return new SimulatedCard(id, PIN, (RSAPublicKey) keys.issuerPublicKey(), keys.adminCardKey(id),
                keys.terminalMasterKey());
    }

    private void applyProfile(Session target, SimulatedCard.Profile profile) {
        target.card.writeProfile(profile);
        journal.append(new SimulatorJournal.Entry(Hex.of(target.cardId), "PROFILE", null, null, null, null, null,
                List.of(profile.studentCode(), profile.fullName(), profile.dateOfBirth(), profile.className(),
                        profile.room(), profile.contractEnd())));
    }

    /** Huy the tren may chu de sinh vien co the nhan the khac. */
    public synchronized String destroy(String cardId, String actor) {
        Session current = current(cardId);
        if (cards.require(current.cardId).state() != Card.TERMINATED) {
            cards.setState(actor, current.cardId, Card.TERMINATED, "Kết thúc giả lập");
        }
        sessions.remove(Hex.of(current.cardId));
        journal.append(SimulatorJournal.Entry.of(Hex.of(current.cardId), "DESTROY"));
        return "Đã hủy thẻ giả lập";
    }

    public synchronized String topup(String cardId, String actor, long amount) {
        Session current = current(cardId);
        LedgerService.TopupToken token = ledger.topupToken(actor, current.cardId, amount, CASHIER_ID);
        Receipt signed = current.card.topup(amount, token.timestamp(), Hex.bytes(token.token()), CASHIER_ID,
                cashierKey());
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "TOPUP", null, amount, null,
                token.timestamp(), null, null));
        submit(actor, current, new Pending(signed, null));
        return "Đã nạp " + amount + " đ";
    }

    /**
     * Ghi mot lenh nap online len chip. Nem loi nghia la chip CHUA nhan tien (lenh duoc ghi lai lan sau). Chip da nhan
     * roi thi khong nem loi nua: bien nhan chua gui duoc thi giu lai, neu khong se cong tien hai lan.
     */
    public synchronized long creditOnce(String cardId, String actor, long amount) {
        Session current = current(cardId);
        LedgerService.TopupToken token = ledger.topupToken(actor, current.cardId, amount, CASHIER_ID);
        Receipt signed = current.card.topup(amount, token.timestamp(), Hex.bytes(token.token()), CASHIER_ID,
                cashierKey());
        Pending pending = new Pending(signed, null);
        try {
            journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "TOPUP", null, amount, null,
                    token.timestamp(), null, null));
            submit(actor, current, pending);
        } catch (RuntimeException e) {
            current.held.add(pending);
            LOG.error("The da nhan tien nhung chua ghi duoc so cai, cardId={}", Hex.of(current.cardId), e);
        }
        return signed.counter();
    }

    public synchronized String pay(String cardId, String actor, int serviceCode, long amount) {
        Session current = current(cardId);
        submit(actor, current, new Pending(sign(current, serviceCode, amount), null));
        return "Đã thanh toán " + amount + " đ";
    }

    public synchronized String payInvoice(String cardId, String actor) {
        Session current = current(cardId);
        List<BillingRepository.Invoice> unpaid = billing.invoices(null, true, current.studentId);
        if (unpaid.isEmpty()) {
            throw conflict("SIM_NO_INVOICE", "Sinh viên này không còn khoản thu nào");
        }
        BillingRepository.Invoice invoice = unpaid.get(0);
        int service = switch (invoice.kind()) {
            case "ELECTRIC" -> 1;
            case "WATER" -> 2;
            default -> 5;
        };
        submit(actor, current, new Pending(sign(current, service, invoice.amount()), invoice.id()));
        return "Đã trả khoản thu " + invoice.kind() + " kỳ " + invoice.period() + ": " + invoice.amount() + " đ";
    }

    public synchronized String gate(String cardId, String actor, int direction, boolean violation) {
        Session current = current(cardId);
        AccessService.GateCheck check = access.check(current.cardId);
        if (!check.allowed()) {
            throw conflict(check.reason(), "Cổng không cho qua");
        }
        access.record(actor, new AccessRepository.Event(Hex.of(current.cardId), direction, violation ? 1 : 0,
                ++current.gateSequence, now(), GATE_ID));
        return (direction == 1 ? "Đã vào cổng" : "Đã ra cổng") + (violation ? " (vi phạm giới nghiêm)" : "");
    }

    /** The da tru tien va ky nhung bien nhan bi giu lai, mo phong mat mang o quay. */
    public synchronized String hold(String cardId, long amount) {
        Session current = current(cardId);
        current.held.add(new Pending(sign(current, 5, amount), null));
        return "Thẻ đã trừ " + amount + " đ nhưng chưa gửi biên nhận";
    }

    /** Gui bien nhan moi trong khi bien nhan cu con bi giu: so cai phai tu choi COUNTER_MISSING. */
    public synchronized String skipAhead(String cardId, String actor, long amount) {
        Session current = current(cardId);
        if (current.held.isEmpty()) {
            throw conflict("SIM_NOTHING_HELD", "Hãy giữ lại một biên nhận trước");
        }
        Pending newest = new Pending(sign(current, 5, amount), null);
        current.held.add(newest);
        submit(actor, current, newest);
        return "Máy chủ đã nhận biên nhận nhảy cóc (không mong đợi)";
    }

    public synchronized String sendHeld(String cardId, String actor) {
        Session current = current(cardId);
        int sent = 0;
        while (!current.held.isEmpty()) {
            submit(actor, current, current.held.peek());
            current.held.remove();
            sent++;
        }
        return "Đã gửi " + sent + " biên nhận đang giữ";
    }

    public synchronized String replayLast(String cardId, String actor) {
        Pending last = last(current(cardId));
        ledger.submit(actor, last.receipt(), null);
        return "Máy chủ đã nhận biên nhận gửi lại (không mong đợi)";
    }

    public synchronized String tamperLast(String cardId, String actor) {
        Receipt r = last(current(cardId)).receipt();
        ledger.submit(actor, new Receipt(r.type(), r.cardId(), r.counter(), r.amount() + 100_000, r.serviceCode(),
                r.timestamp(), r.terminalId(), r.balanceAfter(), r.signature()), null);
        return "Máy chủ đã nhận biên nhận bị sửa (không mong đợi)";
    }

    /** Nhap PIN sai co y de thay bo dem nhap sai giam va the khoa PIN. */
    public synchronized String wrongPin(String cardId) {
        Session current = current(cardId);
        int left = current.card.tryWrongPin();
        journal.append(SimulatorJournal.Entry.of(Hex.of(current.cardId), "WRONG_PIN"));
        return left == 0 ? "PIN sai. Thẻ đã KHÓA PIN, cần mở khóa bằng PUK"
                : "PIN sai. Còn " + left + " lần thử";
    }

    public synchronized String changePin(String cardId, String newPin) {
        Session current = current(cardId);
        current.card.changePin(requirePin(newPin));
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "CHANGE_PIN", null, null, null, null,
                newPin, null));
        return "Đã đổi PIN thẻ";
    }

    public synchronized String unblockWithPuk(String cardId, String newPin) {
        Session current = current(cardId);
        current.card.unblockWithPuk(requirePin(newPin));
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "UNBLOCK", null, null, null, null,
                newPin, null));
        return "Đã mở khóa bằng PUK và đặt PIN mới";
    }

    /** Ghi lai ho so sinh vien tu may chu len the. */
    public synchronized String writeProfile(String cardId) {
        Session current = current(cardId);
        applyProfile(current, profileOf(cards.require(current.cardId)));
        return "Đã ghi hồ sơ sinh viên lên thẻ";
    }

    /** Doc ho so luu tren the (can PIN). */
    public synchronized SimulatedCard.Profile readProfile(String cardId) {
        return current(cardId).card.readProfile();
    }

    /** Ghi anh len the; the chi chua duoc anh JPEG nho nen man hinh phai thu nho truoc khi gui. */
    public synchronized String writePhoto(String cardId, byte[] jpeg) {
        if (!isCardJpeg(jpeg)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHOTO",
                    "Ảnh trên thẻ phải là JPEG không quá " + CARD_PHOTO_MAX_BYTES + " byte");
        }
        Session current = current(cardId);
        current.card.writePhoto(jpeg);
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "PHOTO", null, null, null, null,
                Base64.getEncoder().encodeToString(jpeg), null));
        return "Đã ghi ảnh lên thẻ";
    }

    /** Doc anh luu tren the (can PIN). */
    public synchronized byte[] readPhoto(String cardId) {
        return current(cardId).card.readPhoto();
    }

    private static boolean isCardJpeg(byte[] data) {
        return data != null && data.length > 3 && data.length <= CARD_PHOTO_MAX_BYTES
                && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF;
    }

    /** Kiem tra PIN nguoi cam the nhap. Ghi nhat ky ca dung lan sai vi ca hai deu doi bo dem tren the. */
    public synchronized void checkPin(String cardId, String pin) {
        Session current = current(cardId);
        try {
            current.card.verifyPin(requirePin(pin));
        } catch (CardException e) {
            if (StatusWords.pinTriesRemaining(e.statusWord()).isPresent()) {
                journal.append(SimulatorJournal.Entry.of(Hex.of(current.cardId), "WRONG_PIN"));
            }
            throw e;
        }
        journal.append(SimulatorJournal.Entry.of(Hex.of(current.cardId), "PIN_OK"));
    }

    /** Ho so ma the le ra phai dang giu, theo du lieu hien tai cua may chu. */
    public synchronized SimulatedCard.Profile expectedProfile(String cardId) {
        return SimulatedCard.asStored(profileOf(cards.require(current(cardId).cardId)));
    }

    /** Ma sinh vien (khoa chinh) dang giu the nay. */
    public synchronized long studentIdOf(String cardId) {
        return current(cardId).studentId;
    }

    private static String requirePin(String pin) {
        if (pin == null || !pin.matches("[0-9]{6}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "PIN mới phải gồm 6 chữ số");
        }
        return pin;
    }

    private SimulatedCard.Profile profileOf(Card card) {
        Student student = students.findById(card.studentId()).orElse(null);
        String birth = student == null || student.dateOfBirth() == null ? "" : student.dateOfBirth().format(CARD_DATE);
        String className = student == null || student.className() == null ? "" : student.className();
        String room = student == null || student.roomCode() == null ? ""
                : student.buildingCode() + "-" + student.roomCode();
        return new SimulatedCard.Profile(card.studentCode(), card.fullName(), birth, className, room,
                card.contractEnd() == null ? "" : card.contractEnd().format(CARD_DATE));
    }

    private byte[] cashierKey() {
        return keys.terminalKey(CASHIER_ID, TerminalRepository.CASHIER);
    }

    public synchronized String block(String cardId, String actor) {
        blacklist.add(actor, current(cardId).cardId, "Giả lập báo mất");
        return "Đã đưa thẻ vào blacklist";
    }

    public synchronized String unblock(String cardId, String actor) {
        blacklist.remove(actor, current(cardId).cardId);
        return "Đã gỡ thẻ khỏi blacklist";
    }

    /** cardId rong thi chon the gia duy nhat dang chay (neu co dung mot). */
    private Session current(String cardId) {
        Session found = findSession(cardId);
        if (found == null) {
            throw conflict("SIM_NO_CARD", "Không có thẻ giả lập này (máy chủ khởi động lại thì thẻ giả lập mất)");
        }
        return found;
    }

    private Session findSession(String cardId) {
        if (cardId == null) {
            return sessions.size() == 1 ? sessions.values().iterator().next() : null;
        }
        return sessions.get(cardId.toUpperCase());
    }

    private static Pending last(Session current) {
        if (current.last == null) {
            throw conflict("SIM_NO_RECEIPT", "Chưa có giao dịch nào");
        }
        return current.last;
    }

    private Receipt sign(Session current, int serviceCode, long amount) {
        long time = now();
        Receipt signed = current.card.pay(serviceCode, amount, time, CASHIER_ID, cashierKey());
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "PAY", null, amount, serviceCode, time,
                null, null));
        return signed;
    }

    private void submit(String actor, Session current, Pending pending) {
        ledger.submit(actor, pending.receipt(), pending.invoiceId());
        current.last = pending;
    }

    private void ensureTerminal(String actor, long id, int type, String name) {
        if (terminals.find(id).isEmpty()) {
            terminals.insert(new TerminalRepository.Terminal(id, type, name, true));
            audit.record(actor, "REGISTER_TERMINAL", "TERMINAL", String.valueOf(id), "Đăng ký " + name);
        }
    }

    private static long now() {
        return Instant.now().getEpochSecond();
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
