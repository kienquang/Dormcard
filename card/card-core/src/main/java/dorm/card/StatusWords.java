package dorm.card;

import java.util.OptionalInt;

public final class StatusWords {
    public static final int OK = 0x9000;
    public static final int WRONG_PIN_BASE = 0x63C0;
    public static final int PIN_BLOCKED = 0x6983;
    public static final int NOT_AUTHORIZED = 0x6982;
    public static final int CONDITIONS = 0x6985;
    public static final int CARD_EXPIRED = 0x6984;
    public static final int CARD_TERMINATED = 0x6400;
    public static final int TIME_REGRESSION = 0x6987;
    public static final int NO_FUNDS = 0x6A84;
    public static final int RECORD_NOT_FOUND = 0x6A83;
    public static final int BAD_DATA = 0x6A80;
    public static final int BAD_P1P2 = 0x6A86;
    public static final int WRONG_LENGTH = 0x6700;
    public static final int INS_NOT_SUPPORTED = 0x6D00;
    public static final int CLA_NOT_SUPPORTED = 0x6E00;

    private StatusWords() { }

    public static OptionalInt pinTriesRemaining(int statusWord) {
        if (statusWord == PIN_BLOCKED) {
            return OptionalInt.of(0);
        }
        if ((statusWord & 0xFFF0) == WRONG_PIN_BASE) {
            return OptionalInt.of(statusWord & 0x0F);
        }
        return OptionalInt.empty();
    }
}
