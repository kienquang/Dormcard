package dorm;

import javacard.framework.CardRuntimeException;
import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.AESKey;
import javacard.security.CryptoException;
import javacard.security.HMACKey;
import javacard.security.KeyBuilder;
import javacard.security.MessageDigest;
import javacard.security.RandomData;
import javacard.security.Signature;
import javacardx.crypto.Cipher;

final class KeyVault {
    static final byte TAG_PIN = 0x01, TAG_PUK = 0x02, TAG_ADMIN = (byte) 0xA0;
    private static final short KDF_ROUNDS = 50;
    private static final short HMAC_BLOCK = 64;
    private static final byte[] MAGIC = {
        (byte) 0xD0, (byte) 0x72, (byte) 0x4D, (byte) 0x4B, (byte) 0x45, (byte) 0x59, (byte) 0x2D, (byte) 0x4F,
        (byte) 0x4B, (byte) 0x21, (byte) 0xA5, (byte) 0x5A, (byte) 0x3C, (byte) 0xC3, (byte) 0x96, (byte) 0x69 };

    final byte[] salt = new byte[8];
    final byte[] wrapPin = new byte[32];
    final byte[] wrapPuk = new byte[32];
    final byte[] wrapAdmin = new byte[32];
    final byte[] pendingDek = new byte[16];
    final byte[] kAdmin = new byte[16];
    final byte[] termMaster = new byte[16];

    private final AESKey dekKey;
    private final AESKey kekKey;
    private final Cipher cbc;
    private final Signature hmac;
    private final HMACKey hmacKey;
    private final MessageDigest sha;
    private final byte[] pad;
    private final short hashLen;
    private final RandomData rnd;
    private final byte[] tmp;
    private final byte[] blk;
    private final byte[] dekTmp;

    KeyVault(Cipher cbc, RandomData rnd) {
        dekKey = buildAesKey();
        kekKey = buildAesKey();
        this.cbc = cbc;
        this.rnd = rnd;

        Signature nativeHmac = null;
        HMACKey nativeKey = null;
        try {
            nativeHmac = Signature.getInstance(Signature.ALG_HMAC_SHA_256, false);
            nativeKey = buildHmacKey();
        } catch (CardRuntimeException e) {
            nativeHmac = null;
            nativeKey = null;
        }

        if (nativeHmac != null && nativeKey != null) {
            hmac = nativeHmac;
            hmacKey = nativeKey;
            sha = null;
            pad = null;
            hashLen = (short) 32;
        } else {
            hmac = null;
            hmacKey = null;
            MessageDigest md;
            try {
                md = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);
            } catch (CryptoException e) {
                md = MessageDigest.getInstance(MessageDigest.ALG_SHA, false);
            }
            sha = md;
            hashLen = sha.getLength();
            pad = JCSystem.makeTransientByteArray((short) (HMAC_BLOCK + 32), JCSystem.CLEAR_ON_DESELECT);
        }

        tmp = JCSystem.makeTransientByteArray((short) 64, JCSystem.CLEAR_ON_DESELECT);
        blk = JCSystem.makeTransientByteArray((short) 32, JCSystem.CLEAR_ON_DESELECT);
        dekTmp = JCSystem.makeTransientByteArray((short) 16, JCSystem.CLEAR_ON_DESELECT);
    }

    static AESKey buildAesKey() {
        try {
            return (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES_TRANSIENT_DESELECT, KeyBuilder.LENGTH_AES_128, false);
        } catch (CryptoException e) {
            try {
                return (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES_TRANSIENT_RESET, KeyBuilder.LENGTH_AES_128, false);
            } catch (CryptoException e2) {
                return (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_128, false);
            }
        }
    }

    private static HMACKey buildHmacKey() {
        try {
            return (HMACKey) KeyBuilder.buildKey(
                KeyBuilder.TYPE_HMAC_TRANSIENT_DESELECT, KeyBuilder.LENGTH_HMAC_SHA_256_BLOCK_64, false);
        } catch (CryptoException e) {
            try {
                return (HMACKey) KeyBuilder.buildKey(
                    KeyBuilder.TYPE_HMAC_TRANSIENT_RESET, KeyBuilder.LENGTH_HMAC_SHA_256_BLOCK_64, false);
            } catch (CryptoException e2) {
                return (HMACKey) KeyBuilder.buildKey(
                    KeyBuilder.TYPE_HMAC, KeyBuilder.LENGTH_HMAC_SHA_256_BLOCK_64, false);
            }
        }
    }

    AESKey dek() { return dekKey; }
    boolean hasDek() { return dekKey.isInitialized(); }
    void clearDek() { dekKey.clearKey(); }

    void initIdentity(byte[] b, short pinOff, short pukOff) {
        rnd.generateData(salt, (short) 0, (short) 8);
        rnd.generateData(pendingDek, (short) 0, (short) 16);
        wrapWith(TAG_PIN, b, pinOff, (short) 6, pendingDek, wrapPin, (short) 0);
        wrapWith(TAG_PUK, b, pukOff, (short) 8, pendingDek, wrapPuk, (short) 0);
    }

    void finishAdminWrap() {
        wrapWith(TAG_ADMIN, kAdmin, (short) 0, (short) 16, pendingDek, wrapAdmin, (short) 0);
        Util.arrayFillNonAtomic(pendingDek, (short) 0, (short) 16, (byte) 0);
    }

    boolean unlockWithPin(byte[] b, short off, short len) { return unlock(TAG_PIN, b, off, len, wrapPin); }
    boolean unlockWithPuk(byte[] b, short off, short len) { return unlock(TAG_PUK, b, off, len, wrapPuk); }
    boolean unlockWithAdmin()                             { return unlock(TAG_ADMIN, kAdmin, (short) 0, (short) 16, wrapAdmin); }

    boolean prepareRewrapPin(byte[] b, short off, short len, byte[] out, short outOff) {
        if (!dekKey.isInitialized()) return false;
        try {
            dekKey.getKey(dekTmp, (short) 0);
            wrapWith(TAG_PIN, b, off, len, dekTmp, out, outOff);
            return true;
        } finally {
            Util.arrayFillNonAtomic(dekTmp, (short) 0, (short) 16, (byte) 0);
        }
    }

    void commitWrapPin(byte[] src, short srcOff) {
        Util.arrayCopy(src, srcOff, wrapPin, (short) 0, (short) 32);
    }

    private void deriveKek(byte tag, byte[] s, short sOff, short sLen) {
        if (hmac != null) {
            hmacKey.setKey(s, sOff, sLen);
        }
        try {
            Util.arrayCopyNonAtomic(salt, (short) 0, blk, (short) 0, (short) 8);
            blk[8] = tag;
            blk[9] = 0;
            blk[10] = 0;
            blk[11] = 0;
            blk[12] = 1;

            prf(s, sOff, sLen, blk, (short) 0, (short) 13, tmp, (short) 32);
            Util.arrayCopyNonAtomic(tmp, (short) 32, tmp, (short) 0, hashLen);

            for (short i = 1; i < KDF_ROUNDS; i++) {
                prf(s, sOff, sLen, tmp, (short) 32, hashLen, blk, (short) 0);
                for (short j = 0; j < hashLen; j++) {
                    byte u = blk[j];
                    tmp[j] ^= u;
                    tmp[(short) (32 + j)] = u;
                }
            }
            kekKey.setKey(tmp, (short) 0);
        } finally {
            if (hmacKey != null) hmacKey.clearKey();
            if (pad != null) Util.arrayFillNonAtomic(pad, (short) 0, (short) (HMAC_BLOCK + 32), (byte) 0);
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 64, (byte) 0);
            Util.arrayFillNonAtomic(blk, (short) 0, (short) 32, (byte) 0);
        }
    }

    private void prf(byte[] key, short keyOff, short keyLen,
                     byte[] msg, short msgOff, short msgLen,
                     byte[] out, short outOff) {
        if (hmac != null) {
            hmac.init(hmacKey, Signature.MODE_SIGN);
            hmac.sign(msg, msgOff, msgLen, out, outOff);
            return;
        }
        Util.arrayFillNonAtomic(pad, (short) 0, HMAC_BLOCK, (byte) 0x36);
        for (short k = 0; k < keyLen; k++) {
            pad[k] ^= key[(short) (keyOff + k)];
        }
        sha.reset();
        sha.update(pad, (short) 0, HMAC_BLOCK);
        sha.doFinal(msg, msgOff, msgLen, pad, HMAC_BLOCK);

        Util.arrayFillNonAtomic(pad, (short) 0, HMAC_BLOCK, (byte) 0x5C);
        for (short k = 0; k < keyLen; k++) {
            pad[k] ^= key[(short) (keyOff + k)];
        }
        sha.reset();
        sha.update(pad, (short) 0, HMAC_BLOCK);
        sha.doFinal(pad, HMAC_BLOCK, hashLen, out, outOff);
    }

    private void wrapWith(byte tag, byte[] s, short sOff, short sLen, byte[] dek, byte[] out, short outOff) {
        deriveKek(tag, s, sOff, sLen);
        try {
            buildWrapIv(tag);
            Util.arrayCopyNonAtomic(dek, (short) 0, blk, (short) 0, (short) 16);
            Util.arrayCopyNonAtomic(MAGIC, (short) 0, blk, (short) 16, (short) 16);
            cbc.init(kekKey, Cipher.MODE_ENCRYPT, tmp, (short) 0, (short) 16);
            cbc.doFinal(blk, (short) 0, (short) 32, out, outOff);
        } finally {
            kekKey.clearKey();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 16, (byte) 0);
            Util.arrayFillNonAtomic(blk, (short) 0, (short) 32, (byte) 0);
        }
    }

    private boolean unlock(byte tag, byte[] s, short sOff, short sLen, byte[] wrapped) {
        deriveKek(tag, s, sOff, sLen);
        try {
            buildWrapIv(tag);
            cbc.init(kekKey, Cipher.MODE_DECRYPT, tmp, (short) 0, (short) 16);
            cbc.doFinal(wrapped, (short) 0, (short) 32, blk, (short) 0);
            boolean ok = equalsConstTime(blk, (short) 16, MAGIC, (short) 0, (short) 16);
            if (ok) dekKey.setKey(blk, (short) 0);
            return ok;
        } finally {
            kekKey.clearKey();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 16, (byte) 0);
            Util.arrayFillNonAtomic(blk, (short) 0, (short) 32, (byte) 0);
        }
    }

    private void buildWrapIv(byte tag) {
        Util.arrayCopyNonAtomic(salt, (short) 0, tmp, (short) 0, (short) 8);
        tmp[8] = tag;
        Util.arrayFillNonAtomic(tmp, (short) 9, (short) 7, (byte) 0);
    }

    static boolean equalsConstTime(byte[] a, short aOff, byte[] b, short bOff, short len) {
        byte diff = 0;
        for (short i = 0; i < len; i++) {
            diff |= (byte) (a[(short) (aOff + i)] ^ b[(short) (bOff + i)]);
        }
        return diff == 0;
    }
}
