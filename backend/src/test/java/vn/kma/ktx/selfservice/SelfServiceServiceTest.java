package vn.kma.ktx.selfservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

class SelfServiceServiceTest {
    private final InMemorySelfService.Requests requests = new InMemorySelfService.Requests();
    private final InMemorySelfService.Orders orders = new InMemorySelfService.Orders();
    private final SelfServiceService service = new SelfServiceService(requests, orders, mock(AuditTrail.class),
            mock(vn.kma.ktx.card.CardService.class), 0);

    @Test
    void should_hand_a_paid_order_to_only_one_writer() {
        long id = service.createOrder("sv", 1, 50_000);
        assertFalse(service.claim("admin", id));
        service.confirmPayment("admin", id);

        assertTrue(service.claim("admin", id));
        assertFalse(service.claim("admin", id));
    }

    @Test
    void should_not_let_a_student_cancel_the_order_of_another_student() {
        long id = service.createOrder("sv", 1, 50_000);

        ApiException error = assertThrows(ApiException.class, () -> service.cancelOwnOrder("other", 2, id));

        assertEquals("ORDER_NOT_FOUND", error.code());
        assertEquals(TopupOrder.WAITING_PAYMENT, orders.find(id).orElseThrow().status());
    }

    @Test
    void should_limit_open_orders() {
        service.createOrder("sv", 1, 50_000);
        service.createOrder("sv", 1, 50_000);
        service.createOrder("sv", 1, 50_000);

        assertEquals("TOO_MANY_ORDERS",
                assertThrows(ApiException.class, () -> service.createOrder("sv", 1, 50_000)).code());
    }

    @Test
    void should_refuse_a_second_pending_request_of_the_same_type() {
        service.createRequest("sv", 1, "UNLOCK_PIN", "quen PIN");

        assertEquals("REQUEST_PENDING", assertThrows(ApiException.class,
                () -> service.createRequest("sv", 1, "UNLOCK_PIN", "lan nua")).code());
    }

    @Test
    void should_require_a_reason_to_reject() {
        long id = service.createRequest("sv", 1, "OTHER", "x");

        assertEquals("REASON_REQUIRED",
                assertThrows(ApiException.class, () -> service.decide("admin", id, false, " ")).code());
    }
}
