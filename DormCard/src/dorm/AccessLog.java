package dorm;

import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

final class AccessLog {
    static final byte ENTER = 1;
    static final byte EXIT = 2;
    private static final short CAPACITY = 20;
    private static final short TIMESTAMP_LENGTH = 4;
    private static final short RECORD_LENGTH = 9;
    private static final short SW_RECORD_NOT_FOUND = 0x6A83;
    private static final short MINUTES_PER_DAY = 1440;
    private static final short VIETNAM_OFFSET_MINUTES = 420;

    private final byte[] records = new byte[(short) (CAPACITY * RECORD_LENGTH)];
    private final byte[] expires = new byte[TIMESTAMP_LENGTH];
    private final byte[] pendingRecord =
        JCSystem.makeTransientByteArray(RECORD_LENGTH, JCSystem.CLEAR_ON_DESELECT);
    private short next;
    private short count;
    private short curfewStart;
    private short curfewEnd;
    private boolean configured;

    void configure(byte[] data, short off) {
        short start = Util.getShort(data, (short) (off + TIMESTAMP_LENGTH));
        short end = Util.getShort(data, (short) (off + TIMESTAMP_LENGTH + 2));
        if (start < 0 || start >= MINUTES_PER_DAY || end < 0 || end >= MINUTES_PER_DAY
                || (data[off] | data[(short) (off + 1)]
                    | data[(short) (off + 2)] | data[(short) (off + 3)]) == 0) {
            ISOException.throwIt(Sw.BAD_DATA);
        }

        JCSystem.beginTransaction();
        try {
            Util.arrayCopy(data, off, expires, (short) 0, TIMESTAMP_LENGTH);
            curfewStart = start;
            curfewEnd = end;
            configured = true;
            JCSystem.commitTransaction();
        } finally {
            if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
        }
    }

    void record(byte op, byte[] data, short timestampOff, Session session) {
        if (op != ENTER && op != EXIT) ISOException.throwIt(Sw.BAD_DATA);
        if (!configured) ISOException.throwIt(Sw.CONDITIONS);
        if (compareTimestamp(data, timestampOff, expires, (short) 0) >= 0) {
            ISOException.throwIt(Sw.CARD_EXPIRED);
        }
        if (count > 0 && compareTimestamp(data, timestampOff, records, recordOffset((short) 0)) < 0) {
            ISOException.throwIt(Sw.TIME_REGRESSION);
        }
        if (op == ENTER && isCurfew(data, timestampOff)) ISOException.throwIt(Sw.CONDITIONS);

        Util.arrayCopyNonAtomic(data, timestampOff, pendingRecord, (short) 0, TIMESTAMP_LENGTH);
        pendingRecord[TIMESTAMP_LENGTH] = op;
        session.copyTerminalId(pendingRecord, (short) (TIMESTAMP_LENGTH + 1));
        JCSystem.beginTransaction();
        try {
            Util.arrayCopy(pendingRecord, (short) 0, records, (short) (next * RECORD_LENGTH), RECORD_LENGTH);
            next++;
            if (next == CAPACITY) next = 0;
            if (count < CAPACITY) count++;
            JCSystem.commitTransaction();
        } finally {
            if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
        }
    }

    short read(byte index, byte[] out, short off) {
        short position = (short) (index & 0xFF);
        if (position >= count) ISOException.throwIt(SW_RECORD_NOT_FOUND);
        Util.arrayCopyNonAtomic(records, recordOffset(position), out, off, RECORD_LENGTH);
        return RECORD_LENGTH;
    }

    private short recordOffset(short position) {
        short slot = (short) (next - 1 - position);
        if (slot < 0) slot += CAPACITY;
        return (short) (slot * RECORD_LENGTH);
    }

    private boolean isCurfew(byte[] data, short off) {
        if (curfewStart == curfewEnd) return false;
        short minute = localMinute(data, off);
        if (curfewStart < curfewEnd) return minute >= curfewStart && minute < curfewEnd;
        return minute >= curfewStart || minute < curfewEnd;
    }

    private static short compareTimestamp(byte[] left, short leftOff, byte[] right, short rightOff) {
        for (short i = 0; i < TIMESTAMP_LENGTH; i++) {
            short difference = (short) ((left[(short) (leftOff + i)] & 0xFF)
                - (right[(short) (rightOff + i)] & 0xFF));
            if (difference != 0) return difference;
        }
        return 0;
    }

    private static short localMinute(byte[] timestamp, short off) {
        short seconds = 0;
        short minutes = 0;
        // Divide by 60 one bit at a time, reducing the quotient modulo 1440.
        for (short i = 0; i < TIMESTAMP_LENGTH; i++) {
            short value = (short) (timestamp[(short) (off + i)] & 0xFF);
            for (short mask = 128; mask > 0; mask >>= 1) {
                seconds <<= 1;
                if ((value & mask) != 0) seconds++;
                minutes <<= 1;
                if (seconds >= 60) {
                    seconds -= 60;
                    minutes++;
                }
                if (minutes >= MINUTES_PER_DAY) minutes -= MINUTES_PER_DAY;
            }
        }
        minutes += VIETNAM_OFFSET_MINUTES;
        if (minutes >= MINUTES_PER_DAY) minutes -= MINUTES_PER_DAY;
        return minutes;
    }
}
