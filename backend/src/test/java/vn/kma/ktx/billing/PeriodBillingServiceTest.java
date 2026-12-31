package vn.kma.ktx.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;

/**
 * Ky 2026-12: A1-101 co hai nguoi, du gia phong va chi so dien; chua nhap nuoc. A1-102 co mot nguoi, chua dat gia va
 * chua co don gia nuoc.
 */
class PeriodBillingServiceTest {
    private final BillingRepository billing = mock(BillingRepository.class);
    private final RoomFeeRepository fees = mock(RoomFeeRepository.class);
    private final InvoiceDetailRepository details = mock(InvoiceDetailRepository.class);
    private final AuditTrail audit = mock(AuditTrail.class);
    private final PeriodBillingService service = new PeriodBillingService(
            new BillingService(billing, details, mock(AuthService.class), audit),
            new RoomFeeService(fees, billing, details, audit), billing, fees);

    @BeforeEach
    void data() {
        when(fees.list()).thenReturn(List.of(
                new RoomFeeRepository.RoomFee(1, "A1-101", 300_000L, 2),
                new RoomFeeRepository.RoomFee(2, "A1-102", null, 1),
                new RoomFeeRepository.RoomFee(3, "A1-103", null, 0)));
        when(fees.charges("2026-12-01")).thenReturn(List.of(
                new RoomFeeRepository.Charge(1, "A1-101", 300_000), new RoomFeeRepository.Charge(2, "A1-101", 300_000)));
        when(billing.readings("2026-12")).thenReturn(List.of(
                new BillingRepository.MeterReading(1, "A1-101", "ELECTRIC", "2026-12", 110),
                new BillingRepository.MeterReading(2, "A1-102", "WATER", "2026-12", 20)));
        when(billing.readingAt(1, "ELECTRIC", "2026-11")).thenReturn(OptionalLong.of(100));
        when(billing.readingAt(2, "WATER", "2026-11")).thenReturn(OptionalLong.of(10));
        when(billing.occupants(1)).thenReturn(List.of(1L, 2L));
        when(billing.occupants(2)).thenReturn(List.of(3L));
        when(billing.unitPrice("ELECTRIC", "2026-12")).thenReturn(OptionalLong.of(100));
        when(billing.unitPrice("WATER", "2026-12")).thenReturn(OptionalLong.empty());
    }

    @Test
    void should_preview_new_invoices_without_writing_anything() {
        when(billing.invoiceExists(1, "ROOM", "2026-12")).thenReturn(true);

        PeriodBillingService.Preview preview = service.preview("2026-12");

        assertEquals(List.of(
                new PeriodBillingService.KindSummary("ROOM", 1, 300_000, 1),
                new PeriodBillingService.KindSummary("ELECTRIC", 2, 1_000, 0),
                new PeriodBillingService.KindSummary("WATER", 0, 0, 0)), preview.kinds());
        assertEquals(2, preview.occupiedRooms());
        assertEquals(0, preview.roomsWithReadings());
        verify(billing, never()).insertInvoice(anyLong(), anyString(), anyString(), anyLong());
    }

    @Test
    void should_create_invoices_for_one_room_only() {
        assertEquals(0, service.generate("admin", "2026-12", "A1-102").created());
        assertEquals(4, service.generate("admin", "2026-12", "A1-101").created());
    }

    @Test
    void should_explain_every_room_it_will_skip() {
        List<BillingPlan.Issue> issues = service.preview("2026-12").issues();

        assertTrue(issues.containsAll(List.of(
                new BillingPlan.Issue("A1-101", "WATER", BillingPlan.NO_READING),
                new BillingPlan.Issue("A1-102", "ELECTRIC", BillingPlan.NO_READING),
                new BillingPlan.Issue("A1-102", "ROOM", BillingPlan.NO_ROOM_FEE),
                new BillingPlan.Issue("A1-102", "WATER", BillingPlan.NO_TARIFF))));
        assertEquals(4, issues.size());
    }

    @Test
    void should_create_room_and_utility_invoices_and_skip_what_is_missing() {
        assertEquals(4, service.generate("admin", "2026-12", null).created());

        verify(billing).insertInvoice(1, "ROOM", "2026-12", 300_000);
        verify(billing).insertInvoice(2, "ELECTRIC", "2026-12", 500);
        verify(billing, never()).insertInvoice(anyLong(), org.mockito.ArgumentMatchers.eq("WATER"), anyString(), anyLong());
        verify(audit).record(any(), org.mockito.ArgumentMatchers.eq("GENERATE_ROOM_FEES"), any(), any(), any());
        verify(audit).record(any(), org.mockito.ArgumentMatchers.eq("GENERATE_INVOICES"), any(), any(), any());
    }
}
