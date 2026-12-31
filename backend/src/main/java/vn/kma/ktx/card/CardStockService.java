package vn.kma.ktx.card;

import java.security.SecureRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/**
 * Cap the hai buoc: (1) ghi chip vao kho khi chua biet cho ai, (2) gan the trong kho cho sinh vien tren web, khong can
 * dau doc. Ma the cua the trong kho la ngau nhien vi luc ghi chip chua co sinh vien.
 */
@Service
public class CardStockService {
    private static final Logger LOG = LoggerFactory.getLogger(CardStockService.class);
    private static final String OBJECT_TYPE = "CARD";
    private static final int ID_ATTEMPTS = 20;

    private final CardStockRepository stock;
    private final CardRepository cards;
    private final CardService cardService;
    private final StudentRepository students;
    private final CardKeys keys;
    private final AuditTrail audit;
    private final SecureRandom random = new SecureRandom();

    public CardStockService(CardStockRepository stock, CardRepository cards, CardService cardService,
            StudentRepository students, CardKeys keys, AuditTrail audit) {
        this.stock = stock;
        this.cards = cards;
        this.cardService = cardService;
        this.students = students;
        this.keys = keys;
        this.audit = audit;
    }

    public int available() {
        return stock.count();
    }

    /** Ma moi chua ai dung, ca trong bang the lan trong kho. */
    public byte[] newCardId() {
        for (int attempt = 0; attempt < ID_ATTEMPTS; attempt++) {
            byte[] id = new byte[CardIds.LENGTH];
            random.nextBytes(id);
            if (cards.find(id).isEmpty() && !stock.exists(id)) {
                return id;
            }
        }
        throw new ApiException(HttpStatus.CONFLICT, "CARD_ID_EXHAUSTED", "Không sinh được mã thẻ mới");
    }

    /** Ghi nhan chip vua ghi xong vao kho, kem chung thu do may chu ky. */
    @Transactional
    public void register(String actor, byte[] cardId, byte[] modulus, byte[] exponent) {
        if (cards.find(cardId).isPresent() || stock.exists(cardId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CARD_EXISTS", "Mã thẻ đã được dùng");
        }
        byte[] certificate = keys.signCertificate(cardId, modulus, exponent);
        stock.insert(new CardStockRepository.Stock(cardId, modulus, exponent, certificate));
        record(actor, "STOCK_CARD", cardId, "Ghi chip thẻ vào kho");
    }

    /** Gan the cu nhat trong kho cho sinh vien chua co the; tra ve ma the. Loi thi kho khong bi mat the nao. */
    @Transactional
    public byte[] assign(String actor, long studentId) {
        if (!students.existsById(studentId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên");
        }
        if (cards.hasLiveCard(studentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_HAS_CARD", "Sinh viên đang có thẻ chưa hủy");
        }
        CardStockRepository.Stock taken = stock.takeOldest().orElseThrow(
                () -> new ApiException(HttpStatus.CONFLICT, "STOCK_EMPTY", "Kho thẻ đã hết, hãy ghi thêm chip"));
        cards.insert(taken.cardId(), studentId);
        cards.setPublicKey(taken.cardId(), taken.modulus(), taken.exponent(), taken.certificate());
        cardService.setState(actor, taken.cardId(), Card.ACTIVE, "Gán thẻ từ kho");
        record(actor, "ASSIGN_STOCK_CARD", taken.cardId(), "Gán thẻ trong kho cho sinh viên " + studentId);
        return taken.cardId();
    }

    private void record(String actor, String action, byte[] cardId, String description) {
        audit.record(actor, action, OBJECT_TYPE, Hex.of(cardId), description);
        LOG.info("{} thanh cong, cardId={}, actor={}", action, Hex.of(cardId), actor);
    }
}
