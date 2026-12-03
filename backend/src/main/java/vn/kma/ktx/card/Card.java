package vn.kma.ktx.card;

import java.time.LocalDate;

/** The da phat hanh. cardId la hex; khoa cong khai va chung thu chi dung trong may chu, khong tra ra API. */
public record Card(String cardId, long studentId, String studentCode, String fullName, int state, long balance,
        long lastCounter, long lastTimestamp, Long accessExpiresAt, Integer curfewStart, Integer curfewEnd,
        boolean blacklisted, boolean needsReconciliation, byte[] modulus, byte[] exponent, LocalDate contractEnd) {

    public static final int BLANK = 0;
    public static final int ACTIVE = 1;
    public static final int LOCKED = 2;
    public static final int TERMINATED = 3;

    /** Phan tra ra API. */
    public record View(String cardId, long studentId, String studentCode, String fullName, int state, long balance,
            long lastCounter, Long accessExpiresAt, Integer curfewStart, Integer curfewEnd, boolean blacklisted,
            boolean needsReconciliation) {
    }

    public View view() {
        return new View(cardId, studentId, studentCode, fullName, state, balance, lastCounter, accessExpiresAt,
                curfewStart, curfewEnd, blacklisted, needsReconciliation);
    }

    @Override
    public String toString() {
        return "Card[cardId=" + cardId + ", state=" + state + "]";
    }
}
