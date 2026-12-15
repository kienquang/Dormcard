package dorm.card;

import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.smartcardio.CardException;

final class TerminalMac {
    private static final byte[] PROOF_TAG = {'D', 'C', 'A', '1'};
    private static final byte[] KEY_TAG = {'D', 'C', 'K', '1'};

    private TerminalMac() { }

    static byte[] derive(byte[] master, int role, byte[] id) throws CardException {
        return authenticate(master, KEY_TAG, new byte[] {(byte) role}, id);
    }

    static byte[] proof(byte[] key, byte[] cardId, int role, byte[] id, byte[] nonce) throws CardException {
        return authenticate(key, PROOF_TAG, cardId, new byte[] {(byte) role}, id, nonce);
    }

    private static byte[] authenticate(byte[] key, byte[]... fields) throws CardException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            for (byte[] field : fields) {
                mac.update(field);
            }
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new CardException("Could not compute the terminal MAC", e);
        }
    }
}
