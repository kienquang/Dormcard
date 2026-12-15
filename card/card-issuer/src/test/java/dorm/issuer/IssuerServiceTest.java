package dorm.issuer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class IssuerServiceTest {
    private static final byte[] CARD_ID = { 0, 1, 2, 3, 4, 5, 6, 7 };
    private static final byte[] TERMINAL_ID = { 5, 6, 7, 8 };
    private static IssuerService issuer;
    private static RSAPublicKey cardKey;

    @BeforeAll
    static void generateKeys() throws Exception {
        SecureRandom random = new SecureRandom();
        issuer = IssuerService.generate(random);
        cardKey = IssuerService.generate(random).issuerPublicKey();
    }

    @Test
    void signsTopUpUsingTheCardByteLayout() throws Exception {
        long counter = 0xFFFFFFFFL;
        long amount = 0x80000001L;
        long unixSeconds = 0x01020304L;
        byte[] token = issuer.signTopUp(CARD_ID, counter, amount, 255, unixSeconds, TERMINAL_ID);
        assertEquals(256, token.length);
        assertEquals(issuer.issuerPublicKey().getModulus(), new BigInteger(1, issuer.issuerModulus()));
        assertTrue(issuer.verifyTopUp(CARD_ID, counter, amount, 255, unixSeconds, TERMINAL_ID, token));
        assertFalse(issuer.verifyTopUp(CARD_ID, counter, amount + 1, 255, unixSeconds, TERMINAL_ID, token));

        byte[] expected = {
            'D', 'C', 'T', '1', 0, 1, 2, 3, 4, 5, 6, 7,
            -1, -1, -1, -1, -128, 0, 0, 1, -1, 1, 2, 3, 4, 5, 6, 7, 8
        };
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(issuer.issuerPublicKey());
        verifier.update(expected);
        assertTrue(verifier.verify(token));
    }

    @Test
    void rejectsTopUpFieldsOutsideTheProtocolRanges() {
        assertThrows(IllegalArgumentException.class,
                () -> issuer.signTopUp(CARD_ID, 0, 1, 0, 0, TERMINAL_ID));
        assertThrows(IllegalArgumentException.class,
                () -> issuer.signTopUp(CARD_ID, 1, 0x100000000L, 0, 0, TERMINAL_ID));
        assertThrows(IllegalArgumentException.class,
                () -> issuer.signTopUp(CARD_ID, 1, 1, 256, 0, TERMINAL_ID));
        assertThrows(IllegalArgumentException.class,
                () -> issuer.signTopUp(CARD_ID, 1, 1, 0, -1, TERMINAL_ID));
    }

    @Test
    void terminalKeyAndProofMatchHmacVectors() throws Exception {
        byte[] master = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 };
        byte[] nonce = { 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31 };
        byte[] key = IssuerService.deriveTerminalKey(master, IssuerService.CASHIER, TERMINAL_ID);
        assertArrayEquals(hex("125eb563060826f0e0227756665ad0c8c45dec3f2dc87754b56b7a98902c41c2"), key);
        byte[] proof = IssuerService.createTerminalProof(key, CARD_ID, IssuerService.CASHIER, TERMINAL_ID, nonce);
        assertArrayEquals(hex("cd8b2b2e7d7ea65897900f55a2377c011fa0719933b4993063131abbb46a5a6b"), proof);
    }

    @Test
    void cardCertificateRoundTripsAndRequiresTheTrustedIssuerKey() throws Exception {
        byte[] encoded = issuer.issueCardCertificate(CARD_ID, cardKey).encode();
        CardCertificate certificate = CardCertificate.decode(encoded);
        assertEquals(524, encoded.length);
        assertArrayEquals(CARD_ID, certificate.cardId());
        assertEquals(cardKey.getModulus(), certificate.cardPublicKey().getModulus());
        assertEquals(cardKey.getPublicExponent(), certificate.cardPublicKey().getPublicExponent());
        assertTrue(certificate.verify(issuer.issuerPublicKey()));
        assertFalse(certificate.verify(cardKey));
        assertThrows(IllegalArgumentException.class, () -> CardCertificate.decode(new byte[1]));
    }

    private static byte[] hex(String encoded) {
        byte[] result = new byte[encoded.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(encoded.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }
}
