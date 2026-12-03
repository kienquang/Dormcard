package vn.kma.ktx.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

class AlertServiceTest {
    private static final byte[] CARD = new byte[8];

    private final AlertRepository alerts = mock(AlertRepository.class);
    private final AlertService service = new AlertService(alerts, mock(AuditTrail.class));

    private void open(int remaining) {
        when(alerts.findOpen(1)).thenReturn(Optional.of(new AlertRepository.OpenAlert(1, CARD)));
        when(alerts.countOpenForCard(CARD)).thenReturn(remaining);
    }

    @Test
    void should_clear_the_flag_when_no_other_alert_is_open() {
        open(0);

        assertEquals(true, service.resolve("admin", 1, " đã đối soát ", true).reconciliationCleared());
        verify(alerts).resolve(1, "đã đối soát", "admin");
        verify(alerts).clearReconciliation(CARD);
    }

    @Test
    void should_keep_the_flag_while_other_alerts_are_open() {
        open(2);

        assertEquals(new AlertService.Resolved(false, 2), service.resolve("admin", 1, "x", true));
        verify(alerts, never()).clearReconciliation(any());
    }

    @Test
    void should_keep_the_flag_when_not_asked() {
        open(0);

        service.resolve("admin", 1, "x", false);

        verify(alerts, never()).clearReconciliation(any());
    }

    @Test
    void should_return_not_found_for_a_closed_alert() {
        ApiException error = assertThrows(ApiException.class, () -> service.resolve("admin", 9, "x", false));

        assertEquals("ALERT_NOT_FOUND", error.code());
    }
}
