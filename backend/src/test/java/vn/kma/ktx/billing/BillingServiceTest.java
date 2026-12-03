package vn.kma.ktx.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.web.ApiException;

class BillingServiceTest {
    private final BillingRepository billing = mock(BillingRepository.class);
    private final InvoiceDetailRepository details = mock(InvoiceDetailRepository.class);
    private final BillingService service =
            new BillingService(billing, details, mock(AuthService.class), mock(AuditTrail.class));

    /** Phong 1: thang 10 chi so 100, thang 11 chi so 110, don gia 100 dong, ba nguoi o. */
    private void room(List<Long> occupants) {
        when(billing.readings("2026-11")).thenReturn(
                List.of(new BillingRepository.MeterReading(1, "A1-101", "ELECTRIC", "2026-11", 110)));
        when(billing.readingAt(1, "ELECTRIC", "2026-10")).thenReturn(OptionalLong.of(100));
        when(billing.occupants(1)).thenReturn(occupants);
        when(billing.unitPrice("ELECTRIC", "2026-11")).thenReturn(OptionalLong.of(100));
    }

    @Test
    void should_split_the_room_cost_and_give_the_remainder_to_the_first() {
        room(List.of(1L, 2L, 3L));

        assertEquals(3, service.generate("admin", "2026-11").created());
        verify(billing).insertInvoice(1, "ELECTRIC", "2026-11", 334);
        verify(billing).insertInvoice(2, "ELECTRIC", "2026-11", 333);
        verify(billing).insertInvoice(3, "ELECTRIC", "2026-11", 333);
        // Cach tinh duoc chot: chi so 100 -> 110, don gia 100, chia 3 nguoi.
        verify(details).save(1, "ELECTRIC", "2026-11", new InvoiceDetail("A1-101", 100L, 110L, 10, 100, 3));
    }

    @Test
    void should_skip_students_already_invoiced_for_the_period() {
        room(List.of(1L, 2L));
        when(billing.invoiceExists(1, "ELECTRIC", "2026-11")).thenReturn(true);

        assertEquals(1, service.generate("admin", "2026-11").created());
    }

    @Test
    void should_count_rooms_without_occupants_as_skipped() {
        room(List.of());

        assertEquals(new BillingService.Generated(0, 1), service.generate("admin", "2026-11"));
    }

    @Test
    void should_require_a_tariff() {
        room(List.of(1L));
        when(billing.unitPrice("ELECTRIC", "2026-11")).thenReturn(OptionalLong.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.generate("admin", "2026-11"));

        assertEquals("TARIFF_MISSING", error.code());
    }

    @Test
    void should_reject_a_reading_lower_than_the_previous_one() {
        when(billing.roomExists(1)).thenReturn(true);
        when(billing.readingAt(1, "WATER", "2026-11")).thenReturn(OptionalLong.empty());
        when(billing.readingBefore(1, "WATER", "2026-11")).thenReturn(OptionalLong.of(50));
        when(billing.readingAfter(1, "WATER", "2026-11")).thenReturn(OptionalLong.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> service.addReading("admin", 1, "WATER", "2026-11", 49));

        assertEquals("READING_OUT_OF_ORDER", error.code());
    }
}
