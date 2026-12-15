package dorm;

import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.HMACKey;
import javacard.security.KeyBuilder;
import javacard.security.RandomData;
import javacard.security.Signature;

final class TerminalAuth {
    static final short NONCE_LENGTH = 16;
    static final short PROOF_LENGTH = 37;

    private static final byte[] KEY_DOMAIN = { 'D', 'C', 'K', '1' };
    private static final byte[] AUTH_DOMAIN = { 'D', 'C', 'A', '1' };

    private final byte[] nonce = transientBytes(NONCE_LENGTH);
    private final byte[] pending = transientBytes((short) 1);
    private final byte[] input = transientBytes((short) 33);
    private final byte[] derivedKey = transientBytes((short) 32);
    private HMACKey hmacKey;
    private Signature hmac;

    void challenge(RandomData random, byte[] out) {
        clear();
        random.generateData(nonce, (short) 0, NONCE_LENGTH);
        pending[0] = 1;
        Util.arrayCopyNonAtomic(nonce, (short) 0, out, (short) 0, NONCE_LENGTH);
    }

    void authenticate(byte[] masterKey, byte[] cardId, byte[] data, short off, Session session) {
        if (pending[0] == 0) ISOException.throwIt(Sw.CONDITIONS);
        pending[0] = 0;
        byte role = data[off];
        if (role != Session.TERM_GATE && role != Session.TERM_CASHIER) {
            clear();
            ISOException.throwIt(Sw.NOT_AUTHORIZED);
        }
        if (hmac == null) hmac = Signature.getInstance(Signature.ALG_HMAC_SHA_256, false);
        if (hmacKey == null) hmacKey = (HMACKey) KeyBuilder.buildKey(
            KeyBuilder.TYPE_HMAC_TRANSIENT_DESELECT, KeyBuilder.LENGTH_HMAC_SHA_256_BLOCK_64, false);

        try {
            Util.arrayCopyNonAtomic(KEY_DOMAIN, (short) 0, input, (short) 0, (short) 4);
            Util.arrayCopyNonAtomic(data, off, input, (short) 4, (short) 5);
            hmacKey.setKey(masterKey, (short) 0, (short) 16);
            hmac.init(hmacKey, Signature.MODE_SIGN);
            hmac.sign(input, (short) 0, (short) 9, derivedKey, (short) 0);

            Util.arrayCopyNonAtomic(AUTH_DOMAIN, (short) 0, input, (short) 0, (short) 4);
            Util.arrayCopyNonAtomic(cardId, (short) 0, input, (short) 4, (short) 8);
            Util.arrayCopyNonAtomic(data, off, input, (short) 12, (short) 5);
            Util.arrayCopyNonAtomic(nonce, (short) 0, input, (short) 17, NONCE_LENGTH);
            hmacKey.setKey(derivedKey, (short) 0, (short) 32);
            hmac.init(hmacKey, Signature.MODE_VERIFY);
            if (!hmac.verify(input, (short) 0, (short) 33, data, (short) (off + 5), (short) 32)) {
                ISOException.throwIt(Sw.NOT_AUTHORIZED);
            }
            session.setTerminalOk(role, data, (short) (off + 1));
        } finally {
            clear();
            hmacKey.clearKey();
            Util.arrayFillNonAtomic(derivedKey, (short) 0, (short) 32, (byte) 0);
        }
    }

    void clear() {
        pending[0] = 0;
        Util.arrayFillNonAtomic(nonce, (short) 0, NONCE_LENGTH, (byte) 0);
    }

    private static byte[] transientBytes(short length) {
        return JCSystem.makeTransientByteArray(length, JCSystem.CLEAR_ON_DESELECT);
    }
}
