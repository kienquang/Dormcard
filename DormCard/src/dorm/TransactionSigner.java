package dorm;

import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.CryptoException;
import javacard.security.KeyBuilder;
import javacard.security.KeyPair;
import javacard.security.MessageDigest;
import javacard.security.RSAPublicKey;
import javacardx.crypto.Cipher;

final class TransactionSigner {
    static final short PART_LENGTH = 128;
    static final short RSA_LENGTH = 256;

    private static final byte[] EXPONENT = { 1, 0, 1 };
    // DER DigestInfo prefix for SHA-256, as specified by RSASSA-PKCS1-v1_5.
    private static final byte[] SHA256_DER = {
        0x30, 0x31, 0x30, 0x0D, 0x06, 0x09, 0x60, (byte) 0x86, 0x48, 0x01,
        0x65, 0x03, 0x04, 0x02, 0x01, 0x05, 0x00, 0x04, 0x20
    };
    private static final short DIGEST_OFFSET = 19;
    private static final short DIGEST_INFO_LENGTH = 51;

    private final byte[] issuerModulus = new byte[RSA_LENGTH];
    private final byte[] digestInfo = JCSystem.makeTransientByteArray(
        DIGEST_INFO_LENGTH, JCSystem.CLEAR_ON_DESELECT);
    private byte issuerParts;
    private KeyPair cardKey;
    private RSAPublicKey issuerKey;
    private MessageDigest sha256;
    private Cipher rsa;

    void setIssuerPart(byte part, byte[] data, short off) {
        short offset = partOffset(part);
        if (issuerParts == 2 || part != issuerParts) ISOException.throwIt(Sw.CONDITIONS);
        if ((part == 0 && data[off] >= 0)
                || (part == 1 && (data[(short) (off + PART_LENGTH - 1)] & 1) == 0)) {
            ISOException.throwIt(Sw.BAD_DATA);
        }
        // A partial copy is unpublished until the part counter is updated.
        Util.arrayCopyNonAtomic(data, off, issuerModulus, offset, PART_LENGTH);
        issuerParts++;
    }

    void readPublicPart(byte part, byte[] scratch, byte[] out) {
        short offset = partOffset(part);
        RSAPublicKey key = (RSAPublicKey) signingKey().getPublic();
        if (key.getModulus(scratch, (short) 0) != RSA_LENGTH) ISOException.throwIt(Sw.CONDITIONS);
        Util.arrayCopyNonAtomic(scratch, offset, out, (short) 0, PART_LENGTH);
    }

    void sign(byte[] body, short len, byte[] out) {
        digest(body, len);
        rsa().init(signingKey().getPrivate(), Cipher.MODE_ENCRYPT);
        if (rsa.doFinal(digestInfo, (short) 0, DIGEST_INFO_LENGTH, out, (short) 0) != RSA_LENGTH) {
            ISOException.throwIt(Sw.CONDITIONS);
        }
    }

    boolean verifyTopUp(byte[] body, short len, byte[] signature, byte[] decoded) {
        if (issuerParts != 2) ISOException.throwIt(Sw.CONDITIONS);
        if (issuerKey == null) issuerKey = (RSAPublicKey) KeyBuilder.buildKey(
            KeyBuilder.TYPE_RSA_PUBLIC, KeyBuilder.LENGTH_RSA_2048, false);
        if (!issuerKey.isInitialized()) {
            issuerKey.setModulus(issuerModulus, (short) 0, RSA_LENGTH);
            issuerKey.setExponent(EXPONENT, (short) 0, (short) EXPONENT.length);
        }
        digest(body, len);
        rsa().init(issuerKey, Cipher.MODE_DECRYPT);
        short resultLength;
        try {
            resultLength = rsa.doFinal(signature, (short) 0, RSA_LENGTH, decoded, (short) 0);
        } catch (CryptoException invalidSignature) {
            return false;
        }
        return resultLength == DIGEST_INFO_LENGTH
            && Util.arrayCompare(decoded, (short) 0, digestInfo, (short) 0, DIGEST_INFO_LENGTH) == 0;
    }

    static short partOffset(byte part) {
        if (part == 0) return 0;
        if (part == 1) return PART_LENGTH;
        ISOException.throwIt(Sw.BAD_P1P2);
        return 0;
    }

    private KeyPair signingKey() {
        if (cardKey == null) cardKey = new KeyPair(KeyPair.ALG_RSA_CRT, KeyBuilder.LENGTH_RSA_2048);
        if (!cardKey.getPrivate().isInitialized() || !cardKey.getPublic().isInitialized()) {
            ((RSAPublicKey) cardKey.getPublic()).setExponent(EXPONENT, (short) 0, (short) EXPONENT.length);
            cardKey.genKeyPair();
        }
        return cardKey;
    }

    private Cipher rsa() {
        if (rsa == null) rsa = Cipher.getInstance(Cipher.ALG_RSA_PKCS1, false);
        return rsa;
    }

    private void digest(byte[] body, short len) {
        if (sha256 == null) sha256 = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);
        Util.arrayCopyNonAtomic(SHA256_DER, (short) 0, digestInfo, (short) 0, DIGEST_OFFSET);
        sha256.doFinal(body, (short) 0, len, digestInfo, DIGEST_OFFSET);
    }
}
