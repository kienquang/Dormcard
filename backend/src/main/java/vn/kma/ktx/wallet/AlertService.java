package vn.kma.ktx.wallet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/** Dong canh bao kem ghi chu; co can doi soat cua the chi go khi the khong con canh bao nao mo. */
@Service
public class AlertService {
    private static final Logger LOG = LoggerFactory.getLogger(AlertService.class);

    /** reconciliationCleared: co can doi soat da duoc go. */
    public record Resolved(boolean reconciliationCleared, int remainingForCard) {
    }

    private final AlertRepository alerts;
    private final AuditTrail audit;

    public AlertService(AlertRepository alerts, AuditTrail audit) {
        this.alerts = alerts;
        this.audit = audit;
    }

    @Transactional
    public Resolved resolve(String actor, long alertId, String note, boolean clearReconciliation) {
        AlertRepository.OpenAlert alert = alerts.findOpen(alertId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Không có cảnh báo đang mở này"));
        alerts.resolve(alertId, note.trim(), actor);
        int remaining = alert.cardId() == null ? 0 : alerts.countOpenForCard(alert.cardId());
        boolean cleared = clearReconciliation && alert.cardId() != null && remaining == 0;
        if (cleared) {
            alerts.clearReconciliation(alert.cardId());
        }
        String target = alert.cardId() == null ? String.valueOf(alertId) : Hex.of(alert.cardId());
        audit.record(actor, "RESOLVE_ALERT", "CARD", target,
                "Đóng cảnh báo " + alertId + (cleared ? ", gỡ cờ đối soát" : "") + ": " + note.trim());
        LOG.info("Da dong canh bao, alertId={}, cleared={}, actor={}", alertId, cleared, actor);
        return new Resolved(cleared, remaining);
    }
}
