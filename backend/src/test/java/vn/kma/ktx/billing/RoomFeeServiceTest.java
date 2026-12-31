package vn.kma.ktx.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

class RoomFeeServiceTest {
    private final RoomFeeRepository fees = mock(RoomFeeRepository.class);
    private final BillingRepository billing = mock(BillingRepository.class);
    private final InvoiceDetailRepository details = mock(InvoiceDetailRepository.class);
    private final RoomFeeService service = new RoomFeeService(fees, billing, details, mock(AuditTrail.class));

    @Test
    void should_invoice_each_resident_once_per_period() {
        when(fees.charges("2026-12-01")).thenReturn(
                List.of(new RoomFeeRepository.Charge(1, "A1-101", 300_000),
                        new RoomFeeRepository.Charge(2, "A1-102", 450_000)));
        when(billing.invoiceExists(1, "ROOM", "2026-12")).thenReturn(true);

        assertEquals(1, service.generate("admin", "2026-12"));
        verify(billing).insertInvoice(2, "ROOM", "2026-12", 450_000);
        verify(details).save(2, "ROOM", "2026-12", new InvoiceDetail("A1-102", null, null, 1, 450_000, 1));
    }

    @Test
    void should_reject_a_fee_for_an_unknown_room() {
        ApiException error = assertThrows(ApiException.class, () -> service.setFee("admin", 9, 300_000));

        assertEquals("ROOM_NOT_FOUND", error.code());
    }
}
