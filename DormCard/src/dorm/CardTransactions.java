package dorm;

import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

final class CardTransactions {
    static final byte PAY = 1;
    static final byte TOP_UP = 2;
    static final short REQUEST_LENGTH = 13;
    static final short RECEIPT_LENGTH = 30;

    private static final short TERMINAL_OFFSET = 22;
    private static final short RECEIPT_SLOT_LENGTH = RECEIPT_LENGTH + TransactionSigner.RSA_LENGTH;
    private static final byte[] TOKEN_DOMAIN = { 'D', 'C', 'T', '1' };

    final TransactionSigner signer = new TransactionSigner();
    private final Wallet wallet = new Wallet();
    private final byte[] receiptA = new byte[RECEIPT_SLOT_LENGTH];
    private final byte[] receiptB = new byte[RECEIPT_SLOT_LENGTH];
    private final byte[] body = transientBytes(RECEIPT_LENGTH);
    private final byte[] signature = transientBytes(TransactionSigner.RSA_LENGTH);
    private final byte[] rsaOutput = transientBytes(TransactionSigner.RSA_LENGTH);
    private final byte[] stagedParts = transientBytes((short) 1);
    private byte currentReceipt;

    short readBalance(byte[] out) {
        return wallet.read(out, (short) 0);
    }

    void readPublicPart(byte part, byte[] out) {
        signer.readPublicPart(part, rsaOutput, out);
    }

    void stageTokenPart(byte part, byte[] data, short off) {
        short destination = TransactionSigner.partOffset(part);
        if (part == 1 && stagedParts[0] != 1) {
            clearToken();
            ISOException.throwIt(Sw.CONDITIONS);
        }
        Util.arrayCopyNonAtomic(data, off, signature, destination, TransactionSigner.PART_LENGTH);
        stagedParts[0] = (byte) (part + 1);
    }

    void clearToken() {
        stagedParts[0] = 0;
        Util.arrayFillNonAtomic(signature, (short) 0, TransactionSigner.RSA_LENGTH, (byte) 0);
    }

    void transact(byte kind, byte[] cardId, Session session, byte[] data, short off) {
        boolean credit = kind == TOP_UP;
        try {
            if (credit) verifyToken(cardId, session, data, off);
            wallet.prepare(credit, data, off, (short) (off + 4));
            Util.arrayCopyNonAtomic(cardId, (short) 0, body, (short) 0, (short) 8);
            Util.arrayCopyNonAtomic(data, off, body, (short) 8, (short) 4);
            body[12] = kind;
            Util.arrayCopyNonAtomic(data, (short) (off + 4), body, (short) 13, (short) 9);
            session.copyTerminalId(body, TERMINAL_OFFSET);
            wallet.copyPreparedBalance(body, (short) 26);
            signer.sign(body, RECEIPT_LENGTH, rsaOutput);

            // Publish the new receipt with the wallet state. A tear while writing the
            // inactive slot leaves the previously published receipt intact.
            byte next = (byte) (currentReceipt == 1 ? 2 : 1);
            byte[] receipt = next == 1 ? receiptA : receiptB;
            Util.arrayCopyNonAtomic(body, (short) 0, receipt, (short) 0, RECEIPT_LENGTH);
            Util.arrayCopyNonAtomic(rsaOutput, (short) 0, receipt, RECEIPT_LENGTH, TransactionSigner.RSA_LENGTH);
            JCSystem.beginTransaction();
            try {
                wallet.commitPrepared(data, off);
                currentReceipt = next;
                JCSystem.commitTransaction();
            } finally {
                if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
            }
            Util.arrayCopyNonAtomic(body, (short) 0, data, (short) 0, RECEIPT_LENGTH);
        } finally {
            clearToken();
        }
    }

    short readReceipt(byte part, Session session, byte[] out) {
        if (currentReceipt == 0) ISOException.throwIt(Sw.CONDITIONS);
        byte[] receipt = currentReceipt == 1 ? receiptA : receiptB;
        session.copyTerminalId(body, (short) 0);
        if (Util.arrayCompare(body, (short) 0, receipt, TERMINAL_OFFSET, (short) 4) != 0) {
            ISOException.throwIt(Sw.NOT_AUTHORIZED);
        }
        if (part == 2) {
            Util.arrayCopyNonAtomic(receipt, (short) 0, out, (short) 0, RECEIPT_LENGTH);
            return RECEIPT_LENGTH;
        }
        short off = (short) (RECEIPT_LENGTH + TransactionSigner.partOffset(part));
        Util.arrayCopyNonAtomic(receipt, off, out, (short) 0, TransactionSigner.PART_LENGTH);
        return TransactionSigner.PART_LENGTH;
    }

    private void verifyToken(byte[] cardId, Session session, byte[] data, short off) {
        if (stagedParts[0] != 2) ISOException.throwIt(Sw.CONDITIONS);
        Util.arrayCopyNonAtomic(TOKEN_DOMAIN, (short) 0, body, (short) 0, (short) 4);
        Util.arrayCopyNonAtomic(cardId, (short) 0, body, (short) 4, (short) 8);
        Util.arrayCopyNonAtomic(data, off, body, (short) 12, REQUEST_LENGTH);
        session.copyTerminalId(body, (short) 25);
        if (!signer.verifyTopUp(body, (short) 29, signature, rsaOutput)) {
            ISOException.throwIt(Sw.NOT_AUTHORIZED);
        }
    }

    private static byte[] transientBytes(short length) {
        return JCSystem.makeTransientByteArray(length, JCSystem.CLEAR_ON_DESELECT);
    }
}
