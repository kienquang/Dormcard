package vn.kma.ktx.card;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/** Blacklist la co che chinh khi bao mat the (hop dong muc 8). */
@Service
public class BlacklistService {
    private static final Logger LOG = LoggerFactory.getLogger(BlacklistService.class);

    private final BlacklistRepository blacklist;
    private final CardRepository cards;
    private final AuthService auth;
    private final AuditTrail audit;

    public BlacklistService(BlacklistRepository blacklist, CardRepository cards, AuthService auth, AuditTrail audit) {
        this.blacklist = blacklist;
        this.cards = cards;
        this.auth = auth;
        this.audit = audit;
    }

    public List<BlacklistRepository.Entry> active() {
        return blacklist.active();
    }

    @Transactional
    public void add(String actor, byte[] cardId, String reason) {
        cards.find(cardId).orElseThrow(BlacklistService::cardNotFound);
        insert(actor, cardId, reason.trim());
    }

    /** Sinh vien tu bao mat: chi the cua chinh minh, the cua nguoi khac coi nhu khong ton tai. */
    @Transactional
    public void reportLost(String actor, byte[] cardId) {
        Long studentId = auth.requireUser(actor).studentId();
        Card card = cards.find(cardId).orElseThrow(BlacklistService::cardNotFound);
        if (studentId == null || card.studentId() != studentId) {
            LOG.warn("Bao mat the cua nguoi khac, cardId={}, actor={}", Hex.of(cardId), actor);
            throw cardNotFound();
        }
        insert(actor, cardId, "Sinh viên báo mất thẻ");
    }

    @Transactional
    public void remove(String actor, byte[] cardId) {
        if (!blacklist.remove(cardId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_BLACKLISTED", "Thẻ không nằm trong blacklist");
        }
        audit.record(actor, "UNBLACKLIST_CARD", "CARD", Hex.of(cardId), "Gỡ thẻ khỏi blacklist");
        LOG.info("Da go blacklist, cardId={}, actor={}", Hex.of(cardId), actor);
    }

    private void insert(String actor, byte[] cardId, String reason) {
        if (blacklist.isListed(cardId)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_BLACKLISTED", "Thẻ đã bị chặn");
        }
        blacklist.add(cardId, reason, auth.requireUser(actor).id());
        audit.record(actor, "BLACKLIST_CARD", "CARD", Hex.of(cardId), "Chặn thẻ: " + reason);
        LOG.info("Da chan the, cardId={}, actor={}", Hex.of(cardId), actor);
    }

    private static ApiException cardNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Không tìm thấy thẻ");
    }
}
