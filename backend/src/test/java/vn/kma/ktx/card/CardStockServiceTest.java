package vn.kma.ktx.card;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.crypto.TestKeys;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;

class CardStockServiceTest {
    private static final byte[] ID = {1, 2, 3, 4, 5, 6, 7, 8};
    private static final byte[] MODULUS = new byte[256];
    private static final byte[] EXPONENT = {1, 0, 1};

    private final CardStockRepository stock = mock(CardStockRepository.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final AuditTrail audit = mock(AuditTrail.class);
    private final CardStockService service = new CardStockService(stock, cards,
            new CardService(cards, students, TestKeys.create(), audit), students, TestKeys.create(), audit);

    private void studentWithoutCard() {
        when(students.existsById(1)).thenReturn(true);
        when(cards.hasLiveCard(1)).thenReturn(false);
    }

    private void stockHolds() {
        when(stock.takeOldest()).thenReturn(Optional.of(new CardStockRepository.Stock(ID, MODULUS, EXPONENT,
                new byte[] {9})));
        Card blank = new Card("0102030405060708", 1, "SV1", "A", Card.BLANK, 0, 0, 0, null, null, null, false,
                false, MODULUS, EXPONENT, LocalDate.of(2027, 6, 30));
        when(cards.findForUpdate(any())).thenReturn(Optional.of(blank));
        when(cards.find(any())).thenReturn(Optional.of(blank));
    }

    private String codeOf(Runnable action) {
        return assertThrows(ApiException.class, action::run).code();
    }

    @Test
    void should_move_the_oldest_stock_card_to_the_student_and_activate_it() {
        studentWithoutCard();
        stockHolds();

        byte[] assigned = service.assign("admin", 1);

        assertArrayEquals(ID, assigned);
        verify(cards).insert(ID, 1);
        verify(cards).setPublicKey(ID, MODULUS, EXPONENT, new byte[] {9});
        verify(cards).setState(ID, Card.ACTIVE);
    }

    @Test
    void should_write_an_audit_entry_for_the_assignment() {
        studentWithoutCard();
        stockHolds();

        service.assign("admin", 1);

        verify(audit).record(any(), org.mockito.ArgumentMatchers.eq("ASSIGN_STOCK_CARD"), any(), any(), any());
    }

    @Test
    void should_refuse_a_student_who_already_holds_a_card_without_touching_the_stock() {
        when(students.existsById(1)).thenReturn(true);
        when(cards.hasLiveCard(1)).thenReturn(true);

        assertEquals("STUDENT_HAS_CARD", codeOf(() -> service.assign("admin", 1)));
        verify(stock, never()).takeOldest();
    }

    @Test
    void should_return_404_when_the_student_does_not_exist() {
        when(students.existsById(1)).thenReturn(false);

        assertEquals("STUDENT_NOT_FOUND", codeOf(() -> service.assign("admin", 1)));
        verify(stock, never()).takeOldest();
    }

    @Test
    void should_report_an_empty_stock_without_creating_a_card() {
        studentWithoutCard();
        when(stock.takeOldest()).thenReturn(Optional.empty());

        assertEquals("STOCK_EMPTY", codeOf(() -> service.assign("admin", 1)));
        verify(cards, never()).insert(any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void should_store_a_signed_certificate_when_registering_a_written_chip() {
        service.register("admin", ID, MODULUS, EXPONENT);

        verify(stock).insert(org.mockito.ArgumentMatchers.argThat(entry -> entry.certificate().length > 0
                && java.util.Arrays.equals(entry.cardId(), ID)));
    }

    @Test
    void should_refuse_to_register_a_card_id_that_is_already_in_stock() {
        when(stock.exists(ID)).thenReturn(true);

        assertEquals("CARD_EXISTS", codeOf(() -> service.register("admin", ID, MODULUS, EXPONENT)));
        verify(stock, never()).insert(any());
    }

    @Test
    void should_generate_an_eight_byte_id_that_nobody_uses() {
        when(cards.find(any())).thenReturn(Optional.empty());
        when(stock.exists(any())).thenReturn(false);

        assertEquals(CardIds.LENGTH, service.newCardId().length);
    }

    @Test
    void should_give_up_when_every_generated_id_is_taken() {
        stockHolds();

        assertEquals("CARD_ID_EXHAUSTED", codeOf(service::newCardId));
    }
}
