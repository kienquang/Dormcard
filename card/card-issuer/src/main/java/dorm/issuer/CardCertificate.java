package dorm.issuer;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;

/**
 * Dormcard's fixed-width signed credential. Encoding is DCC1 | cardId[8] |
 * RSA-2048 modulus[256] | issuer RSA signature[256]. The exponent is 65537.
 * The issuer signature covers the first 268 bytes.
 */
public final class CardCertificate {
    private static final byte[] FORMAT = { 'D', 'C', 'C', '1' };
    private static final int ID_LENGTH = 8;
    private static final int MODULUS_OFFSET = FORMAT.length + ID_LENGTH;
    private static final int STATEMENT_LENGTH = MODULUS_OFFSET + IssuerService.RSA_BYTES;
    private static final int CERTIFICATE_LENGTH = STATEMENT_LENGTH + IssuerService.RSA_BYTES;

    private final byte[] encoded;
    private final RSAPublicKey publicKey;

    private CardCertificate(byte[] encoded) throws GeneralSecurityException {
        this.encoded = encoded;
        BigInteger modulus = new BigInteger(1, Arrays.copyOfRange(encoded, MODULUS_OFFSET, STATEMENT_LENGTH));
        if (modulus.bitLength() != IssuerService.RSA_BYTES * Byte.SIZE || !modulus.testBit(0)) {
            throw new IllegalArgumentException("Invalid card RSA modulus");
        }
        publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                new RSAPublicKeySpec(modulus, IssuerService.RSA_EXPONENT));
    }

    public static CardCertificate decode(byte[] encoded) throws GeneralSecurityException {
        byte[] snapshot = IssuerService.requireLength(encoded, CERTIFICATE_LENGTH, "certificate").clone();
        if (!Arrays.equals(FORMAT, Arrays.copyOf(snapshot, FORMAT.length))) {
            throw new IllegalArgumentException("Invalid card certificate format");
        }
        return new CardCertificate(snapshot);
    }

    public byte[] encode() {
        return encoded.clone();
    }

    public byte[] cardId() {
        return Arrays.copyOfRange(encoded, FORMAT.length, MODULUS_OFFSET);
    }

    public RSAPublicKey cardPublicKey() {
        return publicKey;
    }

    public boolean verify(RSAPublicKey trustedIssuerKey) throws GeneralSecurityException {
        if (!IssuerService.validPublicKey(trustedIssuerKey)) {
            throw new IllegalArgumentException("Expected a trusted RSA-2048 issuer key with exponent 65537");
        }
        Signature verifier = Signature.getInstance(IssuerService.RSA_SIGNATURE);
        verifier.initVerify(trustedIssuerKey);
        verifier.update(encoded, 0, STATEMENT_LENGTH);
        return verifier.verify(encoded, STATEMENT_LENGTH, IssuerService.RSA_BYTES);
    }

    static byte[] statement(byte[] cardId, RSAPublicKey cardPublicKey) {
        return ByteBuffer.allocate(STATEMENT_LENGTH).put(FORMAT)
                .put(IssuerService.requireLength(cardId, ID_LENGTH, "cardId"))
                .put(IssuerService.modulusBytes(cardPublicKey)).array();
    }

    static CardCertificate signed(byte[] statement, byte[] signature) throws GeneralSecurityException {
        return new CardCertificate(ByteBuffer.allocate(CERTIFICATE_LENGTH).put(statement).put(signature).array());
    }
}
