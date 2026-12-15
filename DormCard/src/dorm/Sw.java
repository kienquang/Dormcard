package dorm;

final class Sw {
    static final short WRONG_PIN_BASE   = 0x63C0;
    static final short PIN_BLOCKED      = 0x6983;
    static final short NOT_AUTHORIZED   = 0x6982;
    static final short CONDITIONS       = 0x6985;
    static final short CARD_EXPIRED     = 0x6984;
    static final short CARD_TERMINATED  = 0x6400;
    static final short TIME_REGRESSION  = 0x6987;
    static final short NO_FUNDS         = 0x6A84;
    static final short BAD_DATA         = 0x6A80;
    static final short BAD_P1P2         = 0x6A86;
    static final short WRONG_LENGTH     = 0x6700;
    static final short UNKNOWN          = 0x6F00;

    private Sw() { }
}
