package dorm;

import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

final class Wallet {
    private static final short WORD_LENGTH = 4;

    private final byte[] balance = new byte[WORD_LENGTH];
    private final byte[] counter = new byte[WORD_LENGTH];
    private final byte[] preparedBalance =
        JCSystem.makeTransientByteArray(WORD_LENGTH, JCSystem.CLEAR_ON_DESELECT);

    short read(byte[] out, short off) {
        Util.arrayCopyNonAtomic(balance, (short) 0, out, off, WORD_LENGTH);
        Util.arrayCopyNonAtomic(counter, (short) 0, out, (short) (off + WORD_LENGTH), WORD_LENGTH);
        return (short) (2 * WORD_LENGTH);
    }

    void prepare(boolean credit, byte[] data, short counterOff, short amountOff) {
        validateNextCounter(data, counterOff);
        if ((data[amountOff] | data[(short) (amountOff + 1)]
                | data[(short) (amountOff + 2)] | data[(short) (amountOff + 3)]) == 0) {
            ISOException.throwIt(Sw.BAD_DATA);
        }

        short carry = 0;
        for (short i = (short) (WORD_LENGTH - 1); i >= 0; i--) {
            short current = (short) (balance[i] & 0xFF);
            short amount = (short) (data[(short) (amountOff + i)] & 0xFF);
            short result;
            if (credit) {
                result = (short) (current + amount + carry);
                carry = (short) (result >> 8);
            } else {
                result = (short) (current - amount - carry);
                carry = (short) (result < 0 ? 1 : 0);
            }
            preparedBalance[i] = (byte) result;
        }
        if (carry != 0) ISOException.throwIt(credit ? Sw.BAD_DATA : Sw.NO_FUNDS);
    }

    void copyPreparedBalance(byte[] out, short off) {
        Util.arrayCopyNonAtomic(preparedBalance, (short) 0, out, off, WORD_LENGTH);
    }

    // Called inside the transaction that also persists the corresponding receipt.
    void commitPrepared(byte[] data, short counterOff) {
        Util.arrayCopy(preparedBalance, (short) 0, balance, (short) 0, WORD_LENGTH);
        Util.arrayCopy(data, counterOff, counter, (short) 0, WORD_LENGTH);
    }

    private void validateNextCounter(byte[] data, short off) {
        short carry = 1;
        for (short i = (short) (WORD_LENGTH - 1); i >= 0; i--) {
            short next = (short) ((counter[i] & 0xFF) + carry);
            if (data[(short) (off + i)] != (byte) next) ISOException.throwIt(Sw.CONDITIONS);
            carry = (short) (next >> 8);
        }
        if (carry != 0) ISOException.throwIt(Sw.CONDITIONS);
    }
}
