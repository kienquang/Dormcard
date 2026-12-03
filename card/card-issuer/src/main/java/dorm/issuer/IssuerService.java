package dorm.issuer;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAKeyGenParameterSpec;
import java.util.Arrays;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class IssuerService {
    static final int RSA_BYTES = 256;
    static final BigInteger RSA_EXPONENT = RSAKeyGenParameterSpec.F4;
    static final String RSA_SIGNATURE = "SHA256withRSA";
    private static final String HMAC = "HmacSHA256";
    private static final long MAX_UINT32 = 0xFFFFFFFFL;
    private static final byte[] TOP_UP_DOMAIN = "DCT1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] TERMINAL_KEY_DOMAIN = "DCK1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] TERMINAL_PROOF_DOMAIN = "DCA1".getBytes(StandardCharsets.US_ASCII);

    public static final int GATE = 1;
    public static final int CASHIER = 2;

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;

    public IssuerService(KeyPair keyPair) {
        Objects.requireNonNull(keyPair, "keyPair");
        if (!(keyPair.getPublic() instanceof RSAPublicKey)
                || !(keyPair.getPrivate() instanceof RSAPrivateKey)) {
            throw new IllegalArgumentException("Issuer requires an RSA key pair");
        }
        publicKey = (RSAPublicKey) keyPair.getPublic();
        privateKey = (RSAPrivateKey) keyPair.getPrivate();
        if (!validPublicKey(publicKey) || !publicKey.getModulus().equals(privateKey.getModulus())) {
            throw new IllegalArgumentException("Issuer requires matching RSA-2048 keys with exponent 65537");
        }
        if (privateKey instanceof RSAPrivateCrtKey
                && !RSA_EXPONENT.equals(((RSAPrivateCrtKey) privateKey).getPublicExponent())) {
            throw new IllegalArgumentException("Issuer private key must use public exponent 65537");
        }
    }

    public static IssuerService generate(SecureRandom random) throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(new RSAKeyGenParameterSpec(RSA_BYTES * Byte.SIZE, RSA_EXPONENT),
                Objects.requireNonNull(random, "random"));
        return new IssuerService(generator.generateKeyPair());
    }

    public RSAPublicKey issuerPublicKey() {
        return publicKey;
    }

    public byte[] issuerModulus() {
        return modulusBytes(publicKey);
    }

    /**
     * Signs DCT1 | cardId[8] | nextCounter[4] | amount[4] | service[1] |
     * unixSeconds[4] | terminalId[4]. Integers use unsigned big-endian encoding.
     */
    public byte[] signTopUp(byte[] cardId, long nextCounter, long amount, int service,
            long unixSeconds, byte[] terminalId) throws GeneralSecurityException {
        return sign(topUpMessage(cardId, nextCounter, amount, service, unixSeconds, terminalId));
    }

    public boolean verifyTopUp(byte[] cardId, long nextCounter, long amount, int service,
            long unixSeconds, byte[] terminalId, byte[] signature) throws GeneralSecurityException {
        if (signature == null || signature.length != RSA_BYTES) {
            return false;
        }
        Signature verifier = Signature.getInstance(RSA_SIGNATURE);
        verifier.initVerify(publicKey);
        verifier.update(topUpMessage(cardId, nextCounter, amount, service, unixSeconds, terminalId));
        return verifier.verify(signature);
    }

    public CardCertificate issueCardCertificate(byte[] cardId, RSAPublicKey cardPublicKey)
            throws GeneralSecurityException {
        byte[] statement = CardCertificate.statement(cardId, cardPublicKey);
        return CardCertificate.signed(statement, sign(statement));
    }

    /** Derives the key for one card and terminal from DCK1 | role[1] | terminalId[4]. */
    public static byte[] deriveTerminalKey(byte[] termMaster, int role, byte[] terminalId)
            throws GeneralSecurityException {
        byte[] message = ByteBuffer.allocate(9)
                .put(TERMINAL_KEY_DOMAIN)
                .put(terminalRole(role)).put(requireLength(terminalId, 4, "terminalId")).array();
        return hmac(requireLength(termMaster, 16, "termMaster"), message);
    }

    /** Returns HMAC-SHA256 over DCA1 | cardId[8] | role[1] | terminalId[4] | nonce[16]. */
    public static byte[] createTerminalProof(byte[] terminalKey, byte[] cardId, int role,
            byte[] terminalId, byte[] nonce) throws GeneralSecurityException {
        byte[] message = ByteBuffer.allocate(33)
                .put(TERMINAL_PROOF_DOMAIN)
                .put(requireLength(cardId, 8, "cardId")).put(terminalRole(role))
                .put(requireLength(terminalId, 4, "terminalId"))
                .put(requireLength(nonce, 16, "nonce")).array();
        return hmac(requireLength(terminalKey, 32, "terminalKey"), message);
    }

    private byte[] sign(byte[] message) throws GeneralSecurityException {
        Signature signer = Signature.getInstance(RSA_SIGNATURE);
        signer.initSign(privateKey);
        signer.update(message);
        return signer.sign();
    }

    private static byte[] topUpMessage(byte[] cardId, long nextCounter, long amount, int service,
            long unixSeconds, byte[] terminalId) {
        if (nextCounter <= 0 || nextCounter > MAX_UINT32) {
            throw new IllegalArgumentException("nextCounter must be within 1..4294967295");
        }
        if (amount <= 0 || amount > MAX_UINT32) {
            throw new IllegalArgumentException("amount must be within 1..4294967295");
        }
        if (service < 0 || service > 255) {
            throw new IllegalArgumentException("service must be within 0..255");
        }
        if (unixSeconds < 0 || unixSeconds > MAX_UINT32) {
            throw new IllegalArgumentException("unixSeconds must be within 0..4294967295");
        }
        return ByteBuffer.allocate(29)
                .put(TOP_UP_DOMAIN)
                .put(requireLength(cardId, 8, "cardId")).putInt((int) nextCounter)
                .putInt((int) amount).put((byte) service).putInt((int) unixSeconds)
                .put(requireLength(terminalId, 4, "terminalId")).array();
    }

    private static byte terminalRole(int role) {
        if (role != GATE && role != CASHIER) {
            throw new IllegalArgumentException("role must be GATE or CASHIER");
        }
        return (byte) role;
    }

    private static byte[] hmac(byte[] key, byte[] message) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC);
        mac.init(new SecretKeySpec(key, HMAC));
        return mac.doFinal(message);
    }

    static byte[] requireLength(byte[] value, int length, String field) {
        if (value == null || value.length != length) {
            throw new IllegalArgumentException(field + " must contain " + length + " bytes");
        }
        return value;
    }

    static boolean validPublicKey(RSAPublicKey key) {
        return key != null && key.getModulus().signum() > 0
                && key.getModulus().bitLength() == RSA_BYTES * Byte.SIZE
                && key.getModulus().testBit(0)
                && RSA_EXPONENT.equals(key.getPublicExponent());
    }

    static byte[] modulusBytes(RSAPublicKey key) {
        if (!validPublicKey(key)) {
            throw new IllegalArgumentException("Expected an RSA-2048 key with exponent 65537");
        }
        byte[] encoded = key.getModulus().toByteArray();
        return Arrays.copyOfRange(encoded, encoded.length - RSA_BYTES, encoded.length);
    }
}
