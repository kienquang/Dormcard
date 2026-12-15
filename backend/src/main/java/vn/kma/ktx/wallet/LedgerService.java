package vn.kma.ktx.wallet;

import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardRepository;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.receipt.CardLedgerState;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.receipt.ReceiptRejection;
import vn.kma.ktx.receipt.ReceiptType;
import vn.kma.ktx.receipt.ReceiptVerifier;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/** Cap token nap tien va ghi so tu bien nhan the da ky. */
@Service
public class LedgerService {
    private static final Logger LOG = LoggerFactory.getLogger(LedgerService.class);
    private static final long MAX_BALANCE = 50_000_000L;
    private static final int TOPUP_SERVICE_CODE = 0;

    /** Token gan voi dung counter, so tien, thoi diem va thiet bi thu phi; thiet bi phai dung dung cac gia tri nay. */
    public record TopupToken(long amount, long counter, long timestamp, long terminalId, String token) {
        @Override
        public String toString() {
            return "TopupToken[amount=" + amount + ", counter=" + counter + ", terminalId=" + terminalId + "]";
        }
    }

    private final CardRepository cards;
    private final TerminalRepository terminals;
    private final LedgerRepository ledger;
    private final BillingRepository billing;
    private final CardKeys keys;
    private final AuthService auth;
    private final AuditTrail audit;
    private final ReceiptVerifier verifier = new ReceiptVerifier();

    public LedgerService(CardRepository cards, TerminalRepository terminals, LedgerRepository ledger,
            BillingRepository billing, CardKeys keys, AuthService auth, AuditTrail audit) {
        this.cards = cards;
        this.terminals = terminals;
        this.ledger = ledger;
        this.billing = billing;
        this.keys = keys;
        this.auth = auth;
        this.audit = audit;
    }

    /** counter = counter cuoi + 1 nen the chi chap nhan token nay mot lan. */
    public TopupToken topupToken(String actor, byte[] cardId, long amount, long terminalId) {
        return topupToken(actor, cardId, amount, terminalId, Instant.now().getEpochSecond());
    }

    /** Thoi diem do noi goi chon (du lieu demo nap lai lich su); API that luon dung gio may chu. */
    @Transactional
    public TopupToken topupToken(String actor, byte[] cardId, long amount, long terminalId, long timestamp) {
        boolean cashierTerminal = terminals.find(terminalId)
                .map(terminal -> terminal.is(TerminalRepository.CASHIER)).orElse(false);
        if (!cashierTerminal) {
            throw rejected("TERMINAL_NOT_ALLOWED", "Thiết bị không phải quầy thu phí đang hoạt động");
        }
        Card card = requireCard(cards.findForUpdate(cardId));
        if (card.state() != Card.ACTIVE) {
            throw rejected("CARD_NOT_ACTIVE", "Thẻ không ở trạng thái hoạt động");
        }
        if (card.blacklisted()) {
            throw rejected("CARD_BLACKLISTED", "Thẻ đang bị chặn");
        }
        if (card.balance() + amount > MAX_BALANCE) {
            throw rejected("BALANCE_LIMIT", "Số dư sau khi nạp vượt 50.000.000");
        }
        long counter = card.lastCounter() + 1;
        String token = Hex.of(keys.signTopupToken(cardId, counter, amount, TOPUP_SERVICE_CODE, timestamp, terminalId));
        audit.record(actor, "ISSUE_TOPUP_TOKEN", "CARD", card.cardId(),
                "Cấp token nạp " + amount + " đồng, counter " + counter);
        LOG.info("Da cap token nap tien, cardId={}, counter={}, actor={}", card.cardId(), counter, actor);
        return new TopupToken(amount, counter, timestamp, terminalId, token);
    }

    /**
     * Luat o muc 8 hop dong. Canh bao phai duoc luu du bien nhan bi tu choi, nen ApiException khong lam rollback; moi
     * kiem tra deu nam truoc lenh ghi giao dich.
     *
     * @param invoiceId khoan thu duoc tra bang giao dich nay, hoac null
     */
    @Transactional(noRollbackFor = ApiException.class)
    public LedgerRepository.Transaction submit(String actor, Receipt receipt, Long invoiceId) {
        Card card = requireCard(cards.findForUpdate(receipt.cardId()));
        if (card.modulus() == null) {
            throw rejected("CARD_NOT_ACTIVE", "Thẻ chưa phát hành xong");
        }
        boolean terminalAllowed = terminals.find(receipt.terminalId())
                .map(terminal -> terminal.is(TerminalRepository.CASHIER)).orElse(false);
        CardLedgerState state = new CardLedgerState(CardKeys.publicKey(card.modulus(), card.exponent()),
                card.state() == Card.ACTIVE, card.blacklisted(), card.lastCounter(), card.lastTimestamp(),
                card.balance());
        Optional<ReceiptRejection> rejection = verifier.verify(receipt, state, terminalAllowed);
        if (rejection.isPresent()) {
            reportAlert(receipt, card, rejection.get());
            throw rejected(rejection.get().name(), "Biên nhận bị từ chối");
        }
        if (invoiceId != null) {
            requirePayable(invoiceId, card, receipt);
        }
        long id = ledger.insert(receipt, auth.requireUser(actor).id());
        cards.updateLedger(receipt.cardId(), receipt.balanceAfter(), receipt.counter(), receipt.timestamp());
        if (invoiceId != null) {
            billing.markPaid(invoiceId, id);
        }
        String kind = receipt.type() == ReceiptType.TOPUP ? "Nạp " : "Thanh toán ";
        audit.record(actor, "RECORD_TRANSACTION", "CARD", card.cardId(),
                kind + receipt.amount() + " đồng, giao dịch " + id);
        LOG.info("Da ghi so, transactionId={}, cardId={}, counter={}, actor={}", id, card.cardId(),
                receipt.counter(), actor);
        return new LedgerRepository.Transaction(id, card.cardId(), receipt.counter(), receipt.type().code(),
                receipt.amount(), receipt.serviceCode(), receipt.balanceAfter(), receipt.timestamp(),
                receipt.terminalId());
    }

    /** Bien nhan bi tu choi vi khoan thu khong khop van chua tieu counter, gui lai khong kem invoiceId duoc. */
    private void requirePayable(long invoiceId, Card card, Receipt receipt) {
        boolean payable = receipt.type() == ReceiptType.PAY && billing.findForUpdate(invoiceId)
                .map(invoice -> invoice.studentId() == card.studentId() && !invoice.paid()
                        && invoice.amount() == receipt.amount())
                .orElse(false);
        if (!payable) {
            throw rejected("INVOICE_MISMATCH", "Khoản thu không khớp giao dịch");
        }
    }

    private void reportAlert(Receipt receipt, Card card, ReceiptRejection rejection) {
        String kind = switch (rejection) {
            case BAD_SIGNATURE -> "BAD_SIGNATURE";
            case COUNTER_REPLAY -> "REPLAY";
            case COUNTER_MISSING -> "MISSING";
            case BALANCE_MISMATCH -> "LEDGER_MISMATCH";
            default -> null;
        };
        if (kind == null) {
            return;
        }
        ledger.addAlert(receipt.cardId(), kind,
                "Counter gửi lên " + receipt.counter() + ", counter cuối " + card.lastCounter());
        if (rejection == ReceiptRejection.COUNTER_MISSING || rejection == ReceiptRejection.BALANCE_MISMATCH) {
            cards.markNeedsReconciliation(receipt.cardId());
        }
    }

    private static Card requireCard(Optional<Card> card) {
        return card.orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Không tìm thấy thẻ"));
    }

    private static ApiException rejected(String code, String message) {
        LOG.warn("Tu choi giao dich, code={}", code);
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
