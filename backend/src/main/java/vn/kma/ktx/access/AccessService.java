package vn.kma.ktx.access;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardRepository;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/** Cong hoi server truoc khi cho the ENTER/EXIT, roi gui lai ket qua. */
@Service
public class AccessService {
    private static final Logger LOG = LoggerFactory.getLogger(AccessService.class);
    /** The va cong dung gio dia phuong (UTC+7). */
    public static final ZoneId LOCAL_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public record GateCheck(boolean allowed, String reason, String studentCode, String fullName) {
    }

    private final CardRepository cards;
    private final TerminalRepository terminals;
    private final AccessRepository access;
    private final AuditTrail audit;
    private final Clock clock;

    public AccessService(CardRepository cards, TerminalRepository terminals, AccessRepository access,
            AuditTrail audit, Clock clock) {
        this.cards = cards;
        this.terminals = terminals;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    /** Hop dong con hieu luc den het ngay contractEnd. */
    public GateCheck check(byte[] cardId) {
        Card card = require(cardId);
        String reason = null;
        if (card.blacklisted()) {
            reason = "CARD_BLACKLISTED";
        } else if (card.state() != Card.ACTIVE) {
            reason = "CARD_NOT_ACTIVE";
        } else if (card.contractEnd().isBefore(LocalDate.now(clock.withZone(LOCAL_ZONE)))) {
            reason = "CARD_EXPIRED";
        }
        LOG.debug("Cong kiem tra the, cardId={}, reason={}", card.cardId(), reason);
        return new GateCheck(reason == null, reason, card.studentCode(), card.fullName());
    }

    @Transactional
    public void record(String actor, AccessRepository.Event event) {
        byte[] cardId = Hex.cardId(event.cardId());
        require(cardId);
        boolean gate = terminals.find(event.gateId()).map(terminal -> terminal.is(TerminalRepository.GATE))
                .orElse(false);
        if (!gate) {
            LOG.warn("Luot vao ra tu thiet bi khong phai cong, gateId={}", event.gateId());
            throw new ApiException(HttpStatus.CONFLICT, "TERMINAL_NOT_ALLOWED", "Thiết bị không phải cổng");
        }
        access.insert(cardId, event);
        audit.record(actor, "RECORD_ACCESS", "CARD", Hex.of(cardId),
                (event.direction() == 1 ? "Vào" : "Ra") + " cổng " + event.gateId()
                        + (event.result() == 1 ? ", vi phạm giới nghiêm" : ""));
        LOG.info("Da ghi luot vao ra, cardId={}, gateId={}, result={}", Hex.of(cardId), event.gateId(),
                event.result());
    }

    private Card require(byte[] cardId) {
        return cards.find(cardId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Không tìm thấy thẻ"));
    }
}
