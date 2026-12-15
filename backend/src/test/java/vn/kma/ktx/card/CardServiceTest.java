package vn.kma.ktx.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.auth.Role;
import vn.kma.ktx.auth.UserAccount;
import vn.kma.ktx.crypto.TestKeys;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

class CardServiceTest {
    private static final byte[] ID = Hex.bytes("0000000000000001");

    private final CardRepository cards = mock(CardRepository.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final CardService service = new CardService(cards, students, TestKeys.create(), mock(AuditTrail.class));

    private void existing(int state, byte[] modulus) {
        Card card = new Card("0000000000000001", 1, "SV1", "A", state, 0, 0, 0, null, null, null, false, false,
                modulus, modulus, LocalDate.of(2027, 6, 30));
        when(cards.find(any())).thenReturn(Optional.of(card));
        when(cards.findForUpdate(any())).thenReturn(Optional.of(card));
    }

    private String codeOf(Runnable action) {
        return assertThrows(ApiException.class, action::run).code();
    }

    @Test
    void should_hand_out_keys_for_a_new_card() {
        when(students.existsById(1)).thenReturn(true);

        assertEquals(32, service.startIssuance("admin", 1, ID).adminCardKey().length());
        verify(cards).insert(ID, 1);
    }

    @Test
    void should_refuse_a_second_live_card() {
        when(students.existsById(1)).thenReturn(true);
        when(cards.hasLiveCard(1)).thenReturn(true);

        assertEquals("STUDENT_HAS_CARD", codeOf(() -> service.startIssuance("admin", 1, ID)));
        verify(cards, never()).insert(any(), anyLong());
    }

    @Test
    void should_not_hand_out_keys_again_for_an_active_card() {
        existing(Card.ACTIVE, new byte[128]);

        assertEquals("CARD_EXISTS", codeOf(() -> service.startIssuance("admin", 1, ID)));
    }

    @Test
    void should_not_activate_a_card_without_certificate() {
        existing(Card.BLANK, null);

        assertEquals("CARD_NOT_PERSONALIZED", codeOf(() -> service.setState("admin", ID, Card.ACTIVE, null)));
        verify(cards, never()).setState(any(), anyInt());
    }

    @Test
    void should_never_revive_a_terminated_card() {
        existing(Card.TERMINATED, new byte[128]);

        assertEquals("INVALID_STATE_CHANGE", codeOf(() -> service.setState("admin", ID, Card.ACTIVE, null)));
    }

    @Test
    void should_hide_other_students_cards_when_reporting_lost() {
        existing(Card.ACTIVE, new byte[128]);
        BlacklistRepository blacklist = mock(BlacklistRepository.class);
        AuthService auth = mock(AuthService.class);
        when(auth.requireUser("sv2")).thenReturn(new UserAccount(9, "sv2", "x", Role.STUDENT, 2L, false, false));
        BlacklistService lost = new BlacklistService(blacklist, cards, auth, mock(AuditTrail.class));

        assertEquals("CARD_NOT_FOUND", codeOf(() -> lost.reportLost("sv2", ID)));
        verify(blacklist, never()).add(any(), any(), anyLong());
    }
}
