package vn.kma.ktx.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.Signature;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.web.ApiException;

class CardKeysTest {
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static final byte[] CARD_ID = HEX.parseHex("0000000000000001");
    private static final byte[] CHALLENGE = HEX.parseHex("1122334455667788");

    private final CardKeys keys = TestKeys.create();

    /** Giai ma doc lap de doi chieu bo cuc khoi theo muc 5.6 cua hop dong. */
    private static String decrypt(byte[] key, byte[] block) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"));
        return HEX.formatHex(cipher.doFinal(block));
    }

    @Test
    void should_derive_admin_card_key_from_card_id() throws Exception {
        assertEquals("00000000000000010000000000000000",
                decrypt(HEX.parseHex(TestKeys.ADMIN_MASTER), keys.adminCardKey(CARD_ID)));
    }

    @Test
    void should_build_admin_response_from_challenge_and_card_id() throws Exception {
        assertEquals("11223344556677880000000000000001",
                decrypt(keys.adminCardKey(CARD_ID), keys.adminResponse(CARD_ID, CHALLENGE)));
    }

    @Test
    void should_derive_terminal_key_with_hmac_of_role_and_terminal_id() throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(HEX.parseHex(TestKeys.TERMINAL_MASTER), "HmacSHA256"));

        assertArrayEquals(mac.doFinal(HEX.parseHex("44434B31" + "02" + "00000007")), keys.terminalKey(7, 2));
    }

    @Test
    void should_lay_out_topup_token_preimage_in_29_bytes() {
        assertEquals("44435431" + "0000000000000001" + "00000005" + "000186A0" + "00" + "00000064" + "00000007",
                HEX.formatHex(CardKeys.topupPreimage(CARD_ID, 5, 100_000, 0, 100, 7)));
    }

    @Test
    void should_sign_topup_token_verifiable_with_issuer_public_key() throws Exception {
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keys.issuerPublicKey());
        verifier.update(CardKeys.topupPreimage(CARD_ID, 5, 100_000, 0, 100, 7));

        assertTrue(verifier.verify(keys.signTopupToken(CARD_ID, 5, 100_000, 0, 100, 7)));
    }

    @Test
    void should_sign_certificate_verifiable_with_issuer_public_key() throws Exception {
        byte[] modulus = new byte[256];
        modulus[0] = 1;
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keys.issuerPublicKey());
        verifier.update("DCC1".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        verifier.update(CARD_ID);
        verifier.update(modulus);

        assertTrue(verifier.verify(keys.signCertificate(CARD_ID, modulus, HEX.parseHex("010001"))));
    }

    @Test
    void should_refuse_a_certificate_for_a_key_that_is_not_rsa_2048_with_exponent_65537() {
        assertThrows(ApiException.class, () -> keys.signCertificate(CARD_ID, new byte[128], HEX.parseHex("010001")));
        assertThrows(ApiException.class, () -> keys.signCertificate(CARD_ID, new byte[256], HEX.parseHex("000003")));
    }

    @Test
    void should_keep_running_but_refuse_when_keys_are_missing() {
        CardKeys empty = new CardKeys(new KeyProperties("", null, null));

        ApiException error = assertThrows(ApiException.class, () -> empty.adminCardKey(CARD_ID));

        assertEquals("KEYS_NOT_CONFIGURED", error.code());
    }

    @Test
    void should_reject_a_master_key_of_wrong_length() {
        assertThrows(IllegalStateException.class, () -> new CardKeys(new KeyProperties("", "0011", null)));
    }

    @Test
    void should_pad_short_numbers_to_fixed_length() {
        assertArrayEquals(new byte[] {0, 0, 5}, CardKeys.unsigned(java.math.BigInteger.valueOf(5), 3));
    }
}
