package vn.kma.ktx.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.auth.UserAccount;
import vn.kma.ktx.web.ApiException;

class NoticeServiceTest {
    private final NoticeRepository notices = mock(NoticeRepository.class);
    private final BillingRepository billing = mock(BillingRepository.class);
    private final AuthService auth = mock(AuthService.class);
    private final NoticeService service = new NoticeService(notices, billing, auth, mock(AuditTrail.class));

    @BeforeEach
    void data() {
        UserAccount admin = mock(UserAccount.class);
        when(admin.id()).thenReturn(1L);
        when(auth.requireUser("admin")).thenReturn(admin);
        when(billing.invoices("2026-12", true, null)).thenReturn(
                List.of(new BillingRepository.Invoice(4, 7, "SV7", "A", "ROOM", "2026-12", 300_000, null, false)));
    }

    @Test
    void should_notify_only_students_who_still_owe() {
        assertEquals(1, service.send("admin", "2026-12", List.of(7L, 7L, 8L)));

        verify(notices).save(eq(7L), eq("2026-12"), eq(1L), any());
        verify(notices, never()).save(eq(8L), any(), anyLong(), any());
    }

    @Test
    void should_reject_when_nobody_owes() {
        ApiException error = assertThrows(ApiException.class, () -> service.send("admin", "2026-12", List.of(8L)));

        assertEquals("NOTHING_TO_NOTIFY", error.code());
    }
}
