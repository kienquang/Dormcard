package dorm;

import javacard.framework.JCSystem;
import javacard.framework.Util;

final class Session {
    static final byte TERM_NONE = 0;
    static final byte TERM_GATE = 1;
    static final byte TERM_CASHIER = 2;

    private static final short F_PIN = 0, F_ADMIN = 1, F_CHAL = 2, F_TYPE = 3, F_ID = 4;

    private final byte[] f = JCSystem.makeTransientByteArray((short) 8, JCSystem.CLEAR_ON_DESELECT);
    final byte[] challenge = JCSystem.makeTransientByteArray((short) 8, JCSystem.CLEAR_ON_DESELECT);

    boolean isPinOk()   { return f[F_PIN] == 1; }
    boolean isAdminOk() { return f[F_ADMIN] == 1; }
    boolean isTerminalOk(byte type) { return f[F_TYPE] == type && type != TERM_NONE; }
    boolean hasChallenge() { return f[F_CHAL] == 1; }

    void setPinOk()   { f[F_PIN] = 1; }
    void clearPinOk() { f[F_PIN] = 0; }
    void setAdminOk() { f[F_ADMIN] = 1; }
    void clearAdminOk() { f[F_ADMIN] = 0; }
    void setChallengeValid() { f[F_CHAL] = 1; }

    void setTerminalOk(byte type, byte[] id, short off) {
        f[F_TYPE] = type;
        Util.arrayCopyNonAtomic(id, off, f, F_ID, (short) 4);
    }

    void copyTerminalId(byte[] out, short off) {
        Util.arrayCopyNonAtomic(f, F_ID, out, off, (short) 4);
    }

    void clearTerminal() {
        Util.arrayFillNonAtomic(f, F_TYPE, (short) 5, (byte) 0);
    }

    void clearChallenge() {
        f[F_CHAL] = 0;
        Util.arrayFillNonAtomic(challenge, (short) 0, (short) 8, (byte) 0);
    }

    void clear() {
        Util.arrayFillNonAtomic(f, (short) 0, (short) 8, (byte) 0);
        Util.arrayFillNonAtomic(challenge, (short) 0, (short) 8, (byte) 0);
    }
}
