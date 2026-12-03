package vn.kma.ktx.receipt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ReceiptVerifierTest {
    private static final byte[] CARD_ID = {0, 0, 0, 0, 0, 0, 0, 1};
    private static final long LAST_COUNTER = 4;
    private static final long LAST_TIMESTAMP = 1_000;
    private static final long BALANCE = 100_000;

    private static KeyPair cardKeys;
    private final ReceiptVerifier verifier = new ReceiptVerifier();

    @BeforeAll
    static void generateCardKeys() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        cardKeys = generator.generateKeyPair();
    }

    @Test
    void should_build_the_30_byte_preimage_in_contract_order() {
        Receipt receipt = new Receipt(ReceiptType.PAY, CARD_ID, 5, 20_000, 3, 2_000, 7, 80_000, null);

        assertThat(HexFormat.of().withUpperCase().formatHex(receipt.preimage())).isEqualTo(
                "0000000000000001" + "00000005" + "01" + "00004E20" + "03" + "000007D0" + "00000007" + "00013880");
    }

    @Test
    void should_mark_a_topup_with_card_type_2_in_the_preimage() {
        Receipt receipt = new Receipt(ReceiptType.TOPUP, CARD_ID, 5, 20_000, 0, 2_000, 7, 120_000, null);

        assertThat(receipt.preimage()[12]).isEqualTo((byte) 2);
    }

    @Test
    void should_reject_card_id_of_wrong_length() {
        assertThatThrownBy(() -> new Receipt(ReceiptType.PAY, new byte[7], 5, 1, 1, 1, 1, 1, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void should_accept_a_valid_payment() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, 2_000, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).isEmpty();
    }

    @Test
    void should_accept_a_valid_topup() throws GeneralSecurityException {
        Receipt receipt = sign(new Receipt(ReceiptType.TOPUP, CARD_ID, 5, 50_000, 0, 2_000, 7, 150_000, null));

        assertThat(verifier.verify(receipt, ledger(true, false), true)).isEmpty();
    }

    @Test
    void should_reject_when_a_field_was_changed_after_signing() throws GeneralSecurityException {
        Receipt signed = pay(5, 20_000, 2_000, 80_000);
        Receipt tampered = new Receipt(signed.type(), CARD_ID, 5, 1_000, 3, 2_000, 7, 99_000, signed.signature());

        assertThat(verifier.verify(tampered, ledger(true, false), true)).contains(ReceiptRejection.BAD_SIGNATURE);
    }

    @Test
    void should_report_replay_when_counter_was_already_used() throws GeneralSecurityException {
        Receipt receipt = pay(LAST_COUNTER, 20_000, 2_000, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).contains(ReceiptRejection.COUNTER_REPLAY);
    }

    @Test
    void should_report_missing_when_counter_skips_a_value() throws GeneralSecurityException {
        Receipt receipt = pay(LAST_COUNTER + 2, 20_000, 2_000, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).contains(ReceiptRejection.COUNTER_MISSING);
    }

    @Test
    void should_reject_timestamp_older_than_the_last_one() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, LAST_TIMESTAMP - 1, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, false), true))
                .contains(ReceiptRejection.TIMESTAMP_BACKWARDS);
    }

    @Test
    void should_accept_timestamp_equal_to_the_last_one() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, LAST_TIMESTAMP, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).isEmpty();
    }

    @Test
    void should_reject_unregistered_terminal() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, 2_000, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, false), false))
                .contains(ReceiptRejection.TERMINAL_NOT_ALLOWED);
    }

    @Test
    void should_reject_blacklisted_card() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, 2_000, 80_000);

        assertThat(verifier.verify(receipt, ledger(true, true), true)).contains(ReceiptRejection.CARD_BLACKLISTED);
    }

    @Test
    void should_reject_locked_card() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, 2_000, 80_000);

        assertThat(verifier.verify(receipt, ledger(false, false), true)).contains(ReceiptRejection.CARD_NOT_ACTIVE);
    }

    @Test
    void should_reject_balance_that_differs_from_the_ledger() throws GeneralSecurityException {
        Receipt receipt = pay(5, 20_000, 2_000, 90_000);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).contains(ReceiptRejection.BALANCE_MISMATCH);
    }

    @Test
    void should_reject_payment_larger_than_the_balance() throws GeneralSecurityException {
        Receipt receipt = pay(5, BALANCE + 1, 2_000, 0);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).contains(ReceiptRejection.BALANCE_MISMATCH);
    }

    @Test
    void should_reject_zero_amount() throws GeneralSecurityException {
        Receipt receipt = pay(5, 0, 2_000, BALANCE);

        assertThat(verifier.verify(receipt, ledger(true, false), true)).contains(ReceiptRejection.INVALID_AMOUNT);
    }

    @Test
    void should_reject_topup_carrying_a_service_code() throws GeneralSecurityException {
        Receipt receipt = sign(new Receipt(ReceiptType.TOPUP, CARD_ID, 5, 50_000, 3, 2_000, 7, 150_000, null));

        assertThat(verifier.verify(receipt, ledger(true, false), true)).contains(ReceiptRejection.INVALID_SERVICE);
    }

    private static CardLedgerState ledger(boolean active, boolean blacklisted) {
        return new CardLedgerState(cardKeys.getPublic(), active, blacklisted, LAST_COUNTER, LAST_TIMESTAMP, BALANCE);
    }

    private static Receipt pay(long counter, long amount, long timestamp, long balanceAfter)
            throws GeneralSecurityException {
        return sign(new Receipt(ReceiptType.PAY, CARD_ID, counter, amount, 3, timestamp, 7, balanceAfter, null));
    }

    private static Receipt sign(Receipt receipt) throws GeneralSecurityException {
        PrivateKey key = cardKeys.getPrivate();
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(receipt.preimage());
        return new Receipt(receipt.type(), receipt.cardId(), receipt.counter(), receipt.amount(), receipt.serviceCode(),
                receipt.timestamp(), receipt.terminalId(), receipt.balanceAfter(), signer.sign());
    }
}
