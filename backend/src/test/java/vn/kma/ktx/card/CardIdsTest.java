package vn.kma.ktx.card;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CardIdsTest {
    private static byte[] prefix(byte[] id) {
        return Arrays.copyOf(id, 6);
    }

    @Test
    void should_give_the_same_id_for_the_same_student_and_issue_number() {
        assertArrayEquals(CardIds.of("SVTHU01", 1), CardIds.of("SVTHU01", 1));
    }

    @Test
    void should_ignore_case_and_spaces_in_the_student_code() {
        assertArrayEquals(CardIds.of("SVTHU01", 1), CardIds.of("  svthu01 ", 1));
    }

    @Test
    void should_keep_the_prefix_and_change_only_the_issue_number_when_a_card_is_reissued() {
        byte[] first = CardIds.of("SVTHU01", 1);
        byte[] second = CardIds.of("SVTHU01", 2);

        assertArrayEquals(prefix(first), prefix(second));
        assertFalse(Arrays.equals(first, second));
        assertEquals(1, first[7]);
        assertEquals(2, second[7]);
    }

    @Test
    void should_give_different_prefixes_to_different_students() {
        assertFalse(Arrays.equals(prefix(CardIds.of("SVTHU01", 1)), prefix(CardIds.of("SVTHU02", 1))));
    }

    @Test
    void should_always_be_eight_bytes() {
        assertEquals(CardIds.LENGTH, CardIds.of("A", CardIds.MAX_SEQUENCE).length);
    }

    @Test
    void should_reject_an_issue_number_outside_the_two_byte_range() {
        assertThrows(IllegalArgumentException.class, () -> CardIds.of("SVTHU01", 0));
        assertThrows(IllegalArgumentException.class, () -> CardIds.of("SVTHU01", CardIds.MAX_SEQUENCE + 1));
    }
}
