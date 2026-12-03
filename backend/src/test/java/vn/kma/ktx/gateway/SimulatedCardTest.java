package vn.kma.ktx.gateway;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.security.interfaces.RSAPublicKey;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.crypto.TestKeys;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.receipt.ReceiptType;
import vn.kma.ktx.web.Hex;

/** Applet DormCard that tren jCardSim: PIN, PUK, ho so luu tren the va so du doc lai tu the. */
class SimulatedCardTest {
    private static final byte[] ID = Hex.bytes("0000000000000001");
    private static final long TERMINAL = 7;
    private static final String PIN = "123456";

    private final CardKeys keys = TestKeys.create();
    private final SimulatedCard card = new SimulatedCard(ID, PIN, (RSAPublicKey) keys.issuerPublicKey(),
            keys.adminCardKey(ID), keys.terminalMasterKey());

    private byte[] terminalKey() {
        return keys.terminalKey(TERMINAL, 2);
    }

    private Receipt topup(long amount) {
        byte[] token = keys.signTopupToken(ID, card.read(TERMINAL, terminalKey()).counter() + 1, amount, 0, 1000,
                TERMINAL);
        return card.topup(amount, 1000, token, TERMINAL, terminalKey());
    }

    private int statusWord(Runnable action) {
        return assertThrows(CardException.class, action::run).statusWord();
    }

    @Test
    void should_store_the_balance_on_the_card_and_read_it_back() {
        Receipt credited = topup(100_000);
        Receipt paid = card.pay(3, 30_000, 1001, TERMINAL, terminalKey());

        assertEquals(ReceiptType.TOPUP, credited.type());
        assertEquals(ReceiptType.PAY, paid.type());
        assertEquals(new SimulatedCard.Balance(70_000, 2), card.read(TERMINAL, terminalKey()));
        assertEquals(70_000, card.balance());
    }

    @Test
    void should_lock_the_pin_after_three_wrong_attempts_and_refuse_payment() {
        topup(50_000);

        assertEquals(2, card.tryWrongPin());
        assertEquals(1, card.tryWrongPin());
        assertEquals(0, card.tryWrongPin());

        assertEquals(new SimulatedCard.Status(0, 10).pinTries(), card.status().pinTries());
        assertEquals(0x6983, statusWord(() -> card.pay(3, 1_000, 1001, TERMINAL, terminalKey())));
    }

    @Test
    void should_not_reset_the_wrong_pin_counter_when_the_balance_is_read_by_the_cashier_terminal() {
        card.tryWrongPin();

        card.read(TERMINAL, terminalKey());

        assertEquals(2, card.status().pinTries());
    }

    @Test
    void should_unlock_with_puk_and_accept_only_the_new_pin() {
        topup(50_000);
        card.tryWrongPin();
        card.tryWrongPin();
        card.tryWrongPin();

        card.unblockWithPuk("654321");

        assertEquals(3, card.status().pinTries());
        card.pay(3, 1_000, 1001, TERMINAL, terminalKey());
        assertEquals(49_000, card.balance());
    }

    @Test
    void should_change_the_pin() {
        card.changePin("246810");

        assertEquals(0, card.balance());
        assertEquals(3, card.status().pinTries());
    }

    @Test
    void should_refuse_a_pin_that_is_not_six_digits() {
        assertThrows(IllegalArgumentException.class, () -> card.changePin("12"));
    }

    @Test
    void should_write_the_student_profile_to_the_card_and_read_it_back() {
        SimulatedCard.Profile profile = new SimulatedCard.Profile("DM0001", "Nguyễn Văn An", "01012004", "CT5A",
                "101", "30062027");

        card.writeProfile(profile);

        assertEquals(profile, card.readProfile());
    }

    @Test
    void should_keep_the_card_public_key_stable_and_2048_bits() {
        assertEquals(256, card.publicKeyModulus().length);
        assertArrayEquals(card.publicKeyModulus(), card.publicKeyModulus());
        assertArrayEquals(new byte[] {1, 0, 1}, card.publicKeyExponent());
        assertEquals(CardKeys.RSA_BYTES, card.publicKeyModulus().length);
    }
}
