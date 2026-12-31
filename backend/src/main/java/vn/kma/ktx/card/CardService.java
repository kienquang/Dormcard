package vn.kma.ktx.card;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/** Phat hanh the, doi trang thai va tinh response xac thuc admin. */
@Service
public class CardService {
    private static final Logger LOG = LoggerFactory.getLogger(CardService.class);
    private static final String OBJECT_TYPE = "CARD";

    /** Khoa can nap vao the khi phat hanh; khong bao gio ghi log. */
    public record IssuanceKeys(String cardId, String adminCardKey, String terminalMasterKey, String issuerModulus,
            String issuerExponent) {
        @Override
        public String toString() {
            return "IssuanceKeys[cardId=" + cardId + "]";
        }
    }

    private final CardRepository cards;
    private final StudentRepository students;
    private final CardKeys keys;
    private final AuditTrail audit;

    public CardService(CardRepository cards, StudentRepository students, CardKeys keys, AuditTrail audit) {
        this.cards = cards;
        this.students = students;
        this.keys = keys;
        this.audit = audit;
    }

    public List<Card.View> list(Long studentId) {
        return cards.list(studentId).stream().map(Card::view).toList();
    }

    public Card require(byte[] cardId) {
        return cards.find(cardId).orElseThrow(CardService::notFound);
    }

    /**
     * Ma cho lan phat hanh ke tiep cua sinh vien. Dang co the trang do dang (bi dut giua chung) thi dung lai ma cua no;
     * khong thi lay lan cap = so the da cap + 1, bo qua ma da bi dung.
     */
    public byte[] nextCardId(long studentId) {
        Student student = students.findById(studentId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên"));
        List<Card> issued = cards.list(studentId);
        for (Card card : issued) {
            if (card.state() == Card.BLANK) {
                return Hex.cardId(card.cardId());
            }
        }
        for (int sequence = issued.size() + 1; sequence <= CardIds.MAX_SEQUENCE; sequence++) {
            byte[] id = CardIds.of(student.studentCode(), sequence);
            if (cards.find(id).isEmpty()) {
                return id;
            }
        }
        throw rejected("CARD_ID_EXHAUSTED", "Sinh viên đã dùng hết số lần cấp thẻ");
    }

    /** Goi lai voi dung the chua kich hoat cua cung sinh vien thi tra lai khoa, de phat hanh lai khi bi dut giua chung. */
    @Transactional
    public IssuanceKeys startIssuance(String actor, long studentId, byte[] cardId) {
        byte[] terminalMaster = keys.terminalMasterKey();
        IssuanceKeys result = new IssuanceKeys(Hex.of(cardId), Hex.of(keys.adminCardKey(cardId)),
                Hex.of(terminalMaster), Hex.of(keys.issuerModulus()), Hex.of(keys.issuerExponent()));
        Card existing = cards.find(cardId).orElse(null);
        if (existing != null) {
            if (existing.studentId() != studentId || existing.state() != Card.BLANK) {
                throw rejected("CARD_EXISTS", "Mã thẻ đã được dùng");
            }
        } else {
            if (!students.existsById(studentId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên");
            }
            if (cards.hasLiveCard(studentId)) {
                throw rejected("STUDENT_HAS_CARD", "Sinh viên đang có thẻ chưa hủy");
            }
            cards.insert(cardId, studentId);
        }
        record(actor, "START_ISSUANCE", cardId, "Cấp khóa phát hành thẻ");
        return result;
    }

    @Transactional
    public byte[] signCertificate(String actor, byte[] cardId, byte[] modulus, byte[] exponent) {
        if (require(cardId).state() != Card.BLANK) {
            throw rejected("CARD_NOT_BLANK", "Thẻ đã kích hoạt, không cấp lại chứng thư");
        }
        byte[] certificate = keys.signCertificate(cardId, modulus, exponent);
        cards.setPublicKey(cardId, modulus, exponent, certificate);
        record(actor, "SIGN_CARD_CERT", cardId, "Ký chứng thư thẻ");
        return certificate;
    }

    /** 0 -> 1 (da co chung thu), 1 <-> 2, trang thai chua huy -> 3; the da huy khong doi duoc nua. */
    @Transactional
    public Card.View setState(String actor, byte[] cardId, int state, String reason) {
        Card card = cards.findForUpdate(cardId).orElseThrow(CardService::notFound);
        boolean allowed = switch (state) {
            case Card.ACTIVE -> card.state() == Card.BLANK || card.state() == Card.LOCKED;
            case Card.LOCKED -> card.state() == Card.ACTIVE;
            case Card.TERMINATED -> card.state() != Card.TERMINATED;
            default -> false;
        };
        if (!allowed) {
            throw rejected("INVALID_STATE_CHANGE", "Không đổi được trạng thái thẻ như vậy");
        }
        if (state == Card.ACTIVE && card.modulus() == null) {
            throw rejected("CARD_NOT_PERSONALIZED", "Thẻ chưa có chứng thư");
        }
        cards.setState(cardId, state);
        String note = reason == null || reason.isBlank() ? "" : ": " + reason.trim();
        record(actor, "SET_CARD_STATE", cardId, "Đổi trạng thái " + card.state() + " thành " + state + note);
        return require(cardId).view();
    }

    public byte[] adminResponse(String actor, byte[] cardId, byte[] challenge) {
        require(cardId);
        LOG.info("Tinh response admin, cardId={}, actor={}", Hex.of(cardId), actor);
        return keys.adminResponse(cardId, challenge);
    }

    private void record(String actor, String action, byte[] cardId, String description) {
        audit.record(actor, action, OBJECT_TYPE, Hex.of(cardId), description);
        LOG.info("{} thanh cong, cardId={}, actor={}", action, Hex.of(cardId), actor);
    }

    private static ApiException rejected(String code, String message) {
        LOG.warn("Tu choi thao tac the, code={}", code);
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Không tìm thấy thẻ");
    }
}
