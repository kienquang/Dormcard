package vn.kma.ktx.simulator;

import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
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
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.kma.ktx.gateway.CardException;
import vn.kma.ktx.gateway.PcscHost;
import dorm.card.StatusWords;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.access.AccessRepository;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.card.BlacklistService;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardAssigned;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.card.CardStockService;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.wallet.LedgerService;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/**
 * Thao tac voi the trong dau doc PC/SC de thu va demo, di qua dung cac dich vu that (phat hanh, token, so cai, cong).
 * CHI bat khi ktx.simulator.enabled=true vi quan tri co the tu nap tien va may chu tu nhap PIN thay nguoi cam the.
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
    private final CardStockService stock;
    private final LedgerService ledger;
    private final AccessService access;
    private final BlacklistService blacklist;
    private final TerminalRepository terminals;
    private final BillingRepository billing;
    private final CardKeys keys;
    private final AuditTrail audit;
    private final SimulatorJournal journal;
    private final StudentRepository students;
    private final PcscHost host;
    /** Cac the may chu biet, theo ma the (hex); doc lai tu nhat ky sau khi khoi dong lai. */
    private final Map<String, Session> sessions = new LinkedHashMap<>();

    public SimulatorService(CardService cards, CardStockService stock, LedgerService ledger, AccessService access, BlacklistService blacklist,
            TerminalRepository terminals, BillingRepository billing, CardKeys keys, AuditTrail audit,
            SimulatorJournal journal, StudentRepository students, PcscHost host) {
        this.cards = cards;
        this.stock = stock;
        this.ledger = ledger;
        this.access = access;
        this.blacklist = blacklist;
        this.terminals = terminals;
        this.billing = billing;
        this.keys = keys;
        this.audit = audit;
        this.journal = journal;
        this.students = students;
        this.host = host;
        LOG.warn("CHE DO GIA LAP THE DANG BAT: khong dung cho van hanh that");
    }

    @Override
    public void run(ApplicationArguments args) {
        restore();
    }

    /** Bo danh sach the trong bo nho roi doc lai tu nhat ky (giong luc khoi dong lai may chu). */
    public synchronized void reload() {
        sessions.clear();
        restore();
    }

    /**
     * Nho lai cac the da phat hanh sau khi khoi dong lai may chu. Du lieu nam tren the nen khong gui lenh nao; chi can
     * ma the, chu the va PIN hien tai. Bo qua the da huy hoac khong con trong CSDL.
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
                Session restored = reattach(item.getKey(), item.getValue());
                if (restored != null) {
                    sessions.put(item.getKey(), restored);
                    LOG.info("Da khoi phuc the gia lap {}", item.getKey());
                }
            } catch (RuntimeException e) {
                LOG.warn("Khong khoi phuc duoc the gia lap {}: {}", item.getKey(), e.getClass().getSimpleName());
            }
        }
    }

    /**
     * null neu the da huy hoac con nam trong kho (chua gan cho ai). Chu the den tu NEW (cap truc tiep) hoac ASSIGN
     * (gan tu kho).
     */
    private Session reattach(String cardHex, List<SimulatorJournal.Entry> entries) {
        String first = entries.get(0).op();
        if (!"NEW".equals(first) && !"STOCK".equals(first)) {
            return null;
        }
        Long studentId = null;
        String pin = PIN;
        for (SimulatorJournal.Entry entry : entries) {
            switch (entry.op()) {
                case "DESTROY" -> {
                    return null;
                }
                case "NEW", "ASSIGN" -> studentId = entry.studentId();
                case "CHANGE_PIN", "UNBLOCK" -> pin = entry.text();
                default -> {
                }
            }
        }
        if (studentId == null) {
            return null;
        }
        byte[] id = Hex.bytes(cardHex);
        if (cards.require(id).state() == Card.TERMINATED) {
            return null;
        }
        return new Session(id, studentId, host.attach(id, pin, keys.adminCardKey(id)));
    }

    /** null neu khong thao tac duoc voi the mang ma nay. */
    public synchronized State state(String cardId) {
        Session found = findSession(cardId);
        return found == null || !host.holds(found.cardId) ? null : stateOf(found);
    }

    /** Moi the dang thao tac duoc, theo thu tu phat hanh. */
    public synchronized List<State> states() {
        return sessions.values().stream().filter(session -> host.holds(session.cardId)).map(this::stateOf).toList();
    }

    /** Ten dau doc dang dung. */
    public String readerName() {
        return host.description();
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
        // Kiem tra truoc khi tao ho so the tren may chu, de khong de lai the dang phat hanh do dang.
        host.requireBlankCard();
        ensureTerminal(actor, GATE_ID, TerminalRepository.GATE, "Cổng giả lập");
        ensureTerminal(actor, CASHIER_ID, TerminalRepository.CASHIER, "Quầy giả lập");
        byte[] id = cards.nextCardId(studentId);
        cards.startIssuance(actor, studentId, id);
        SimulatedCard card = newCard(id);
        // Ghi nho ngay sau khi chip da nhan khoa: neu buoc sau loi, quan tri van thay va thu hoi duoc the.
        Session created = new Session(id, studentId, card);
        sessions.put(Hex.of(id), created);
        journal.append(new SimulatorJournal.Entry(Hex.of(id), "NEW", studentId, null));
        cards.signCertificate(actor, id, card.publicKeyModulus(), card.publicKeyExponent());
        cards.setState(actor, id, Card.ACTIVE, "Giả lập phát hành");
        card.writeProfile(profileOf(cards.require(id)));
        return "Đã phát hành thẻ " + Hex.of(id);
    }

    /**
     * Buoc 1 cua cap the hang loat: ghi chip trang thanh the trong kho, chua gan sinh vien. Chip tu sinh khoa; may chu
     * chi nho ma the, khoa cong khai va chung thu de buoc gan (tren web) khong can cham vao chip.
     */
    public synchronized String issueStock(String actor) {
        host.requireBlankCard();
        ensureTerminal(actor, GATE_ID, TerminalRepository.GATE, "Cổng giả lập");
        ensureTerminal(actor, CASHIER_ID, TerminalRepository.CASHIER, "Quầy giả lập");
        byte[] id = stock.newCardId();
        SimulatedCard card = newCard(id);
        // Chip da nhan khoa roi: ghi nhat ky truoc, de neu buoc sau loi van truy ra duoc ma the nao da bi ghi.
        journal.append(SimulatorJournal.Entry.of(Hex.of(id), "STOCK"));
        try {
            stock.register(actor, id, card.publicKeyModulus(), card.publicKeyExponent());
        } catch (RuntimeException e) {
            LOG.error("Chip da ghi nhung chua dua duoc vao kho, cardId={}", Hex.of(id), e);
            throw e;
        }
        return "Đã ghi chip thẻ " + Hex.of(id) + " vào kho";
    }

    /** Chi doc: nem loi neu dau doc khong co chip trang (de script kiem tra truoc khi ghi). */
    public synchronized void requireBlankCard() {
        host.requireBlankCard();
    }

    /** The trong kho vua duoc gan: nho chu the de dau doc thao tac duoc, va ghi ho so len chip neu chip dang o dau doc. */
    @EventListener
    public synchronized void onAssigned(CardAssigned event) {
        byte[] id = Hex.bytes(event.cardId());
        try {
            journal.append(new SimulatorJournal.Entry(event.cardId(), "ASSIGN", event.studentId(), null));
            Session adopted = new Session(id, event.studentId(), host.attach(id, PIN, keys.adminCardKey(id)));
            sessions.put(event.cardId(), adopted);
            if (host.holds(id)) {
                adopted.card.writeProfile(profileOf(cards.require(id)));
            }
        } catch (RuntimeException e) {
            LOG.warn("Chua nho/ghi ho so cho the vua gan, cardId={}: {}", event.cardId(), e.getClass().getSimpleName());
        }
    }

    private SimulatedCard newCard(byte[] id) {
        return host.personalize(id, PIN, (RSAPublicKey) keys.issuerPublicKey(), keys.adminCardKey(id),
                keys.terminalMasterKey());
    }

    /** Huy the tren may chu de sinh vien co the nhan the khac. */
    public synchronized String destroy(String cardId, String actor) {
        Session current = known(cardId);
        if (cards.require(current.cardId).state() != Card.TERMINATED) {
            cards.setState(actor, current.cardId, Card.TERMINATED, "Kết thúc giả lập");
        }
        sessions.remove(Hex.of(current.cardId));
        journal.append(SimulatorJournal.Entry.of(Hex.of(current.cardId), "DESTROY"));
        return terminateChip(current) ? "Đã hủy thẻ và ghi trạng thái hủy xuống chip"
                : "Đã hủy thẻ trên máy chủ, nhưng chưa ghi được xuống chip";
    }

    /** Máy chủ đã hủy rồi nên chip không ghi được cũng chỉ báo lại, không hoàn tác. */
    private boolean terminateChip(Session found) {
        String cardId = Hex.of(found.cardId);
        if (!host.holds(found.cardId)) {
            LOG.warn("The khong nam trong dau doc nen chua ghi trang thai huy, cardId={}", cardId);
            return false;
        }
        try {
            found.card.terminate();
            LOG.info("Da ghi trang thai huy xuong chip, cardId={}", cardId);
            return true;
        } catch (vn.kma.ktx.gateway.CardException | vn.kma.ktx.gateway.CardUnreachableException e) {
            LOG.warn("Chua ghi duoc trang thai huy xuong chip, cardId={}", cardId, e);
            return false;
        }
    }

    public synchronized String topup(String cardId, String actor, long amount) {
        Session current = current(cardId);
        LedgerService.TopupToken token = ledger.topupToken(actor, current.cardId, amount, CASHIER_ID);
        Receipt signed = current.card.topup(amount, token.timestamp(), Hex.bytes(token.token()), CASHIER_ID,
                cashierKey());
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
        return left == 0 ? "PIN sai. Thẻ đã KHÓA PIN, cần mở khóa bằng PUK"
                : "PIN sai. Còn " + left + " lần thử";
    }

    public synchronized String changePin(String cardId, String newPin) {
        Session current = current(cardId);
        current.card.changePin(requirePin(newPin));
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "CHANGE_PIN", null, newPin));
        return "Đã đổi PIN thẻ";
    }

    public synchronized String unblockWithPuk(String cardId, String newPin) {
        Session current = current(cardId);
        current.card.unblockWithPuk(requirePin(newPin));
        journal.append(new SimulatorJournal.Entry(Hex.of(current.cardId), "UNBLOCK", null, newPin));
        return "Đã mở khóa bằng PUK và đặt PIN mới";
    }

    /** Ghi lai ho so sinh vien tu may chu len the. */
    public synchronized String writeProfile(String cardId) {
        Session current = current(cardId);
        current.card.writeProfile(profileOf(cards.require(current.cardId)));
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

    /** Kiem tra PIN nguoi cam the nhap; the tu dem lan sai. */
    public synchronized void checkPin(String cardId, String pin) {
        current(cardId).card.verifyPin(requirePin(pin));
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

    /** The may chu biet va dang thao tac duoc. */
    private Session current(String cardId) {
        Session found = known(cardId);
        if (!host.holds(found.cardId)) {
            throw conflict("SIM_NO_CARD", host.absentMessage());
        }
        return found;
    }

    /** cardId rong thi chon the duy nhat may chu biet (neu co dung mot). */
    private Session known(String cardId) {
        Session found = findSession(cardId);
        if (found == null) {
            throw conflict("SIM_NO_CARD", host.absentMessage());
        }
        return found;
    }

    private Session findSession(String cardId) {
        if (cardId == null) {
            // Khong noi the nao thi la the dang nam trong dau doc.
            return sessions.values().stream().filter(session -> host.holds(session.cardId)).findFirst().orElse(null);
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
