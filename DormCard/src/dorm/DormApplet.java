package dorm;

import javacard.framework.*;
import javacard.security.AESKey;
import javacard.security.RandomData;
import javacardx.crypto.Cipher;

public class DormApplet extends Applet {

    static final byte CLA_DORM = (byte) 0xB0;
    static final byte VERSION = 1;

    static final byte INS_VERIFY_PIN    = 0x20;
    static final byte INS_CHANGE_PIN    = 0x21;
    static final byte INS_UNBLOCK_PUK   = 0x22;
    static final byte INS_UNBLOCK_ADMIN = 0x23;
    static final byte INS_GET_STATUS    = 0x24;
    static final byte INS_LOGOUT        = 0x25;

    static final byte INS_SET_FIELD     = 0x30;
    static final byte INS_GET_FIELD     = 0x31;
    static final byte INS_WRITE_PHOTO   = 0x32;
    static final byte INS_READ_PHOTO    = 0x33;

    static final byte INS_BALANCE       = 0x40;
    static final byte INS_PAY           = 0x41;
    static final byte INS_TOP_UP        = 0x42;
    static final byte INS_ENTER         = 0x50;
    static final byte INS_EXIT          = 0x51;
    static final byte INS_GET_ACCESS_LOG = 0x52;
    static final byte INS_GET_PUBKEY    = 0x53;
    static final byte INS_STAGE_TOP_UP  = 0x54;
    static final byte INS_GET_RECEIPT   = 0x55;
    static final byte INS_GET_CHALLENGE = 0x71;
    static final byte INS_AUTH_TERMINAL = 0x72;
    static final byte INS_AUTH_ADMIN    = 0x73;

    static final byte INS_PERSONALIZE   = 0x70;
    static final byte INS_SET_STATE     = (byte) 0x80;

    static final byte STATE_BLANK = 0, STATE_ACTIVE = 1, STATE_LOCKED = 2, STATE_TERMINATED = 3;

    static final short PIN_LEN = 6;
    static final short PUK_LEN = 8;
    static final short PHOTO_MAX = 4096;
    static final short PHOTO_CHUNK = 192;

    private static final byte BIT_IDENTITY = 0x01;
    private static final byte BIT_KEYS     = 0x02;
    private static final byte FINAL_REQUIRED = (byte) (BIT_IDENTITY | BIT_KEYS);

    private static final byte[]  FIELD_MAX       = { 12, 48, 8, 32, 8, 8, 8 };
    private static final short[] FIELD_CIPHER    = { 16, 48, 16, 32, 16, 16, 16 };
    private static final short[] SLOT_OFF        = { 0, 33, 98, 131, 180, 213, 246 };
    private static final short   PROFILE_SIZE    = 279;
    private static final byte    FIELD_PHOTO_LEN = 0x10;

    private byte state = STATE_BLANK;
    private byte progress = 0;
    private short photoLen = 0;
    final byte[] cardId = new byte[8];
    private final byte[] profile = new byte[PROFILE_SIZE];
    private final byte[] photo = new byte[PHOTO_MAX];
    private final byte[] photoSalt = new byte[8];
    private final OwnerPIN pin;
    private final OwnerPIN puk;

    final KeyVault vault;
    final Session session;
    private final TerminalAuth terminalAuth;
    private final CardTransactions transactions;
    private final AccessLog accessLog;

    private final byte[] tmp;
    private final Cipher cbc;
    private final Cipher ecb;
    private final AESKey adminKey;
    private final RandomData rnd;

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        DormApplet applet = new DormApplet();
        if (bArray[bOffset] == 0) {
            applet.register();
        } else {
            applet.register(bArray, (short) (bOffset + 1), bArray[bOffset]);
        }
    }

    private DormApplet() {
        pin = new OwnerPIN((byte) 3, (byte) PIN_LEN);
        puk = new OwnerPIN((byte) 10, (byte) PUK_LEN);
        session = new Session();
        terminalAuth = new TerminalAuth();
        transactions = new CardTransactions();
        accessLog = new AccessLog();
        tmp = JCSystem.makeTransientByteArray((short) 128, JCSystem.CLEAR_ON_DESELECT);
        cbc = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_CBC_NOPAD, false);
        ecb = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_ECB_NOPAD, false);
        adminKey = KeyVault.buildAesKey();
        rnd = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
        vault = new KeyVault(cbc, rnd);
    }

    byte state() { return state; }

    public void deselect() {
        logout();
    }

    public void process(APDU apdu) {
        if (selectingApplet()) return;

        byte[] buf = apdu.getBuffer();
        if (buf[ISO7816.OFFSET_CLA] != CLA_DORM) ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);

        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_VERIFY_PIN:    verifyPin(apdu); break;
            case INS_CHANGE_PIN:    changePin(apdu); break;
            case INS_UNBLOCK_PUK:   unblockPuk(apdu); break;
            case INS_UNBLOCK_ADMIN: unblockAdmin(apdu); break;
            case INS_GET_STATUS:    getStatus(apdu); break;
            case INS_LOGOUT:        logout(); break;
            case INS_SET_FIELD:     setField(apdu); break;
            case INS_GET_FIELD:     getField(apdu); break;
            case INS_WRITE_PHOTO:   writePhoto(apdu); break;
            case INS_READ_PHOTO:    readPhoto(apdu); break;
            case INS_BALANCE:       readBalance(apdu); break;
            case INS_PAY:           transact(apdu, CardTransactions.PAY); break;
            case INS_TOP_UP:        transact(apdu, CardTransactions.TOP_UP); break;
            case INS_ENTER:         recordAccess(apdu, AccessLog.ENTER); break;
            case INS_EXIT:          recordAccess(apdu, AccessLog.EXIT); break;
            case INS_GET_ACCESS_LOG: readAccessLog(apdu); break;
            case INS_GET_PUBKEY:    readPublicKey(apdu); break;
            case INS_STAGE_TOP_UP:  stageTopUp(apdu); break;
            case INS_GET_RECEIPT:   readReceipt(apdu); break;
            case INS_GET_CHALLENGE: getChallenge(apdu); break;
            case INS_AUTH_TERMINAL: authTerminal(apdu); break;
            case INS_AUTH_ADMIN:    authAdmin(apdu); break;
            case INS_PERSONALIZE:   personalize(apdu); break;
            case INS_SET_STATE:     setState(apdu); break;
            default: ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void verifyPin(APDU apdu) {
        requireActive();
        byte[] buf = apdu.getBuffer();
        short lc = receive(apdu);
        if (lc != PIN_LEN) ISOException.throwIt(Sw.WRONG_LENGTH);
        checkDigits(buf, ISO7816.OFFSET_CDATA, PIN_LEN);
        checkPinOrThrow(buf, ISO7816.OFFSET_CDATA);
        if (!vault.unlockWithPin(buf, ISO7816.OFFSET_CDATA, PIN_LEN)) ISOException.throwIt(Sw.UNKNOWN);
        session.setPinOk();
    }

    private void changePin(APDU apdu) {
        requireActive();
        if (!session.isPinOk()) ISOException.throwIt(Sw.NOT_AUTHORIZED);
        byte[] buf = apdu.getBuffer();
        short lc = receive(apdu);
        if (lc != (short) (2 * PIN_LEN)) ISOException.throwIt(Sw.WRONG_LENGTH);
        short oldOff = ISO7816.OFFSET_CDATA;
        short newOff = (short) (ISO7816.OFFSET_CDATA + PIN_LEN);
        checkDigits(buf, oldOff, PIN_LEN);
        checkDigits(buf, newOff, PIN_LEN);
        checkPinOrThrow(buf, oldOff);
        if (!vault.prepareRewrapPin(buf, newOff, PIN_LEN, tmp, (short) 0)) ISOException.throwIt(Sw.UNKNOWN);
        JCSystem.beginTransaction();
        try {
            pin.update(buf, newOff, (byte) PIN_LEN);
            vault.commitWrapPin(tmp, (short) 0);
            JCSystem.commitTransaction();
        } finally {
            if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 32, (byte) 0);
        }
    }

    private void unblockPuk(APDU apdu) {
        requireActive();
        byte[] buf = apdu.getBuffer();
        short lc = receive(apdu);
        if (lc != (short) (PUK_LEN + PIN_LEN)) ISOException.throwIt(Sw.WRONG_LENGTH);
        short pukOff = ISO7816.OFFSET_CDATA;
        short newOff = (short) (ISO7816.OFFSET_CDATA + PUK_LEN);
        checkDigits(buf, pukOff, PUK_LEN);
        checkDigits(buf, newOff, PIN_LEN);
        checkOrThrow(puk, buf, pukOff, (byte) PUK_LEN);
        if (!vault.unlockWithPuk(buf, pukOff, PUK_LEN)) ISOException.throwIt(Sw.UNKNOWN);
        if (!vault.prepareRewrapPin(buf, newOff, PIN_LEN, tmp, (short) 0)) {
            vault.clearDek();
            ISOException.throwIt(Sw.UNKNOWN);
        }
        JCSystem.beginTransaction();
        try {
            pin.update(buf, newOff, (byte) PIN_LEN);
            vault.commitWrapPin(tmp, (short) 0);
            JCSystem.commitTransaction();
        } finally {
            if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 32, (byte) 0);
        }
        puk.reset();
        session.clear();
        clearTerminal();
        vault.clearDek();
    }

    private void unblockAdmin(APDU apdu) {
        requireActive();
        if (!session.isAdminOk() || !vault.hasDek()) ISOException.throwIt(Sw.NOT_AUTHORIZED);
        byte[] buf = apdu.getBuffer();
        short lc = receive(apdu);
        if (lc != PIN_LEN) ISOException.throwIt(Sw.WRONG_LENGTH);
        checkDigits(buf, ISO7816.OFFSET_CDATA, PIN_LEN);
        if (!vault.prepareRewrapPin(buf, ISO7816.OFFSET_CDATA, PIN_LEN, tmp, (short) 0)) ISOException.throwIt(Sw.UNKNOWN);
        JCSystem.beginTransaction();
        try {
            pin.update(buf, ISO7816.OFFSET_CDATA, (byte) PIN_LEN);
            vault.commitWrapPin(tmp, (short) 0);
            puk.resetAndUnblock();
            JCSystem.commitTransaction();
        } finally {
            if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 32, (byte) 0);
        }
    }

    private void getStatus(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        buf[0] = state;
        buf[1] = pin.getTriesRemaining();
        buf[2] = puk.getTriesRemaining();
        Util.arrayCopyNonAtomic(cardId, (short) 0, buf, (short) 3, (short) 8);
        buf[11] = VERSION;
        apdu.setOutgoingAndSend((short) 0, (short) 12);
    }

    private void logout() {
        session.clear();
        clearTerminal();
        vault.clearDek();
        adminKey.clearKey();
        pin.reset();
        puk.reset();
    }

    private void setField(APDU apdu) {
        requireActive();
        byte[] buf = apdu.getBuffer();
        short code = (short) (buf[ISO7816.OFFSET_P1] & 0xFF);
        if (code < 1 || code > 7) ISOException.throwIt(Sw.BAD_P1P2);
        if (isAdminField(code)) {
            if (!session.isAdminOk() || !vault.hasDek()) ISOException.throwIt(Sw.NOT_AUTHORIZED);
        } else {
            requireDek();
        }
        short lc = receive(apdu);
        short i = (short) (code - 1);
        if (lc > FIELD_MAX[i]) ISOException.throwIt(Sw.WRONG_LENGTH);
        short cl = FIELD_CIPHER[i];

        rnd.generateData(tmp, (short) 0, (short) 16);
        Util.arrayFillNonAtomic(tmp, (short) 16, cl, (byte) 0);
        if (lc > 0) {
            Util.arrayCopyNonAtomic(buf, ISO7816.OFFSET_CDATA, tmp, (short) 16, lc);
        }
        cbc.init(vault.dek(), Cipher.MODE_ENCRYPT, tmp, (short) 0, (short) 16);
        cbc.doFinal(tmp, (short) 16, cl, tmp, (short) 64);

        short off = SLOT_OFF[i];
        JCSystem.beginTransaction();
        try {
            profile[off] = (byte) lc;
            Util.arrayCopy(tmp, (short) 0, profile, (short) (off + 1), (short) 16);
            Util.arrayCopy(tmp, (short) 64, profile, (short) (off + 17), cl);
            JCSystem.commitTransaction();
        } finally {
            if (JCSystem.getTransactionDepth() != 0) JCSystem.abortTransaction();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 128, (byte) 0);
        }
    }

    private void getField(APDU apdu) {
        requireActive();
        requireDek();
        byte[] buf = apdu.getBuffer();
        short code = (short) (buf[ISO7816.OFFSET_P1] & 0xFF);
        if (code == FIELD_PHOTO_LEN) {
            Util.setShort(buf, (short) 0, photoLen);
            apdu.setOutgoingAndSend((short) 0, (short) 2);
            return;
        }
        if (code < 1 || code > 7) ISOException.throwIt(Sw.BAD_P1P2);
        short i = (short) (code - 1);
        short off = SLOT_OFF[i];
        short len = (short) (profile[off] & 0xFF);
        if (len == 0) return;
        short cl = FIELD_CIPHER[i];
        try {
            cbc.init(vault.dek(), Cipher.MODE_DECRYPT, profile, (short) (off + 1), (short) 16);
            cbc.doFinal(profile, (short) (off + 17), cl, tmp, (short) 0);
            Util.arrayCopyNonAtomic(tmp, (short) 0, buf, (short) 0, len);
        } finally {
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 128, (byte) 0);
        }
        apdu.setOutgoingAndSend((short) 0, len);
    }

    private void writePhoto(APDU apdu) {
        requireActive();
        requireDek();
        byte[] buf = apdu.getBuffer();
        short offset = Util.makeShort(buf[ISO7816.OFFSET_P1], buf[ISO7816.OFFSET_P2]);
        short lc = receive(apdu);
        if (lc > PHOTO_CHUNK) ISOException.throwIt(Sw.WRONG_LENGTH);
        if (offset < 0 || (offset & 0x0F) != 0) ISOException.throwIt(Sw.BAD_P1P2);
        if (offset == 0) {
            photoLen = 0;
            rnd.generateData(photoSalt, (short) 0, (short) 8);
        } else if (offset != photoLen) {
            ISOException.throwIt(Sw.BAD_P1P2);
        }
        if ((short) (offset + lc) > PHOTO_MAX) ISOException.throwIt(Sw.BAD_DATA);
        ctr(buf, ISO7816.OFFSET_CDATA, lc, offset);
        Util.arrayCopy(buf, ISO7816.OFFSET_CDATA, photo, offset, lc);
        short end = (short) (offset + lc);
        if (end > photoLen) photoLen = end;
    }

    private void readPhoto(APDU apdu) {
        requireActive();
        requireDek();
        byte[] buf = apdu.getBuffer();
        short offset = Util.makeShort(buf[ISO7816.OFFSET_P1], buf[ISO7816.OFFSET_P2]);
        if (offset < 0 || (offset & 0x0F) != 0 || offset > photoLen) ISOException.throwIt(Sw.BAD_P1P2);
        short le = apdu.setOutgoing();
        short n = (short) (photoLen - offset);
        if (n > PHOTO_CHUNK) n = PHOTO_CHUNK;
        if (n > le) n = le;
        Util.arrayCopyNonAtomic(photo, offset, buf, (short) 0, n);
        ctr(buf, (short) 0, n, offset);
        apdu.setOutgoingLength(n);
        apdu.sendBytes((short) 0, n);
    }

    private void ctr(byte[] d, short dOff, short len, short fileOff) {
        short block = (short) (fileOff >> 4);
        short done = 0;
        try {
            ecb.init(vault.dek(), Cipher.MODE_ENCRYPT);
            while (done < len) {
                Util.arrayCopyNonAtomic(photoSalt, (short) 0, tmp, (short) 0, (short) 8);
                Util.arrayFillNonAtomic(tmp, (short) 8, (short) 6, (byte) 0);
                tmp[14] = (byte) (block >> 8);
                tmp[15] = (byte) block;
                ecb.doFinal(tmp, (short) 0, (short) 16, tmp, (short) 16);
                short n = (short) (len - done);
                if (n > 16) n = 16;
                for (short j = 0; j < n; j++) {
                    d[(short) (dOff + done + j)] ^= tmp[(short) (16 + j)];
                }
                done += 16;
                block++;
            }
        } finally {
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 32, (byte) 0);
        }
    }

    private void getChallenge(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        byte kind = buf[ISO7816.OFFSET_P1];
        if (kind == 1) {
            requireActive();
            requireParameters(buf, true);
            clearTerminal();
            terminalAuth.challenge(rnd, buf);
            apdu.setOutgoingAndSend((short) 0, TerminalAuth.NONCE_LENGTH);
            return;
        }
        if (kind != 0) ISOException.throwIt(Sw.BAD_P1P2);
        if (state == STATE_BLANK) ISOException.throwIt(Sw.CONDITIONS);
        rnd.generateData(session.challenge, (short) 0, (short) 8);
        session.setChallengeValid();
        Util.arrayCopyNonAtomic(session.challenge, (short) 0, buf, (short) 0, (short) 8);
        apdu.setOutgoingAndSend((short) 0, (short) 8);
    }

    private void authTerminal(APDU apdu) {
        requireActive();
        byte[] buf = apdu.getBuffer();
        session.clearTerminal();
        transactions.clearToken();
        try {
            requireParameters(buf, false);
            receiveExact(apdu, TerminalAuth.PROOF_LENGTH);
            terminalAuth.authenticate(vault.termMaster, cardId, buf, ISO7816.OFFSET_CDATA, session);
        } finally {
            terminalAuth.clear();
        }
    }

    private void readBalance(APDU apdu) {
        requireActive();
        byte[] buf = apdu.getBuffer();
        requireParameters(buf, false);
        if (!isPinValid() && !session.isTerminalOk(Session.TERM_CASHIER)) {
            ISOException.throwIt(Sw.NOT_AUTHORIZED);
        }
        apdu.setOutgoingAndSend((short) 0, transactions.readBalance(buf));
    }

    private void transact(APDU apdu, byte kind) {
        requireTerminal(Session.TERM_CASHIER);
        byte[] buf = apdu.getBuffer();
        try {
            requireParameters(buf, false);
            if (kind == CardTransactions.PAY && !isPinValid()) ISOException.throwIt(Sw.NOT_AUTHORIZED);
            receiveExact(apdu, CardTransactions.REQUEST_LENGTH);
            if (apdu.setOutgoing() < CardTransactions.RECEIPT_LENGTH) ISOException.throwIt(Sw.WRONG_LENGTH);
            apdu.setOutgoingLength(CardTransactions.RECEIPT_LENGTH);
            transactions.transact(kind, cardId, session, buf, ISO7816.OFFSET_CDATA);
        } finally {
            transactions.clearToken();
        }
        apdu.sendBytes((short) 0, CardTransactions.RECEIPT_LENGTH);
    }

    private void stageTopUp(APDU apdu) {
        requireTerminal(Session.TERM_CASHIER);
        byte[] buf = apdu.getBuffer();
        try {
            requireParameters(buf, true);
            receiveExact(apdu, TransactionSigner.PART_LENGTH);
            transactions.stageTokenPart(buf[ISO7816.OFFSET_P1], buf, ISO7816.OFFSET_CDATA);
        } catch (RuntimeException problem) {
            transactions.clearToken();
            throw problem;
        }
    }

    private void readPublicKey(APDU apdu) {
        requireActive();
        byte[] buf = apdu.getBuffer();
        requireParameters(buf, true);
        transactions.readPublicPart(buf[ISO7816.OFFSET_P1], buf);
        apdu.setOutgoingAndSend((short) 0, TransactionSigner.PART_LENGTH);
    }

    private void readReceipt(APDU apdu) {
        requireTerminal(Session.TERM_CASHIER);
        byte[] buf = apdu.getBuffer();
        requireParameters(buf, true);
        short length = transactions.readReceipt(buf[ISO7816.OFFSET_P1], session, buf);
        apdu.setOutgoingAndSend((short) 0, length);
    }

    private void recordAccess(APDU apdu, byte action) {
        requireTerminal(Session.TERM_GATE);
        byte[] buf = apdu.getBuffer();
        requireParameters(buf, false);
        receiveExact(apdu, (short) 4);
        accessLog.record(action, buf, ISO7816.OFFSET_CDATA, session);
    }

    private void readAccessLog(APDU apdu) {
        requireTerminal(Session.TERM_GATE);
        byte[] buf = apdu.getBuffer();
        requireParameters(buf, true);
        short length = accessLog.read(buf[ISO7816.OFFSET_P1], buf, (short) 0);
        apdu.setOutgoingAndSend((short) 0, length);
    }

    private void requireTerminal(byte role) {
        requireActive();
        if (!session.isTerminalOk(role)) ISOException.throwIt(Sw.NOT_AUTHORIZED);
    }

    private boolean isPinValid() {
        return session.isPinOk() && pin.isValidated();
    }

    private void clearTerminal() {
        session.clearTerminal();
        terminalAuth.clear();
        transactions.clearToken();
    }

    private static void requireParameters(byte[] buf, boolean allowP1) {
        if ((!allowP1 && buf[ISO7816.OFFSET_P1] != 0) || buf[ISO7816.OFFSET_P2] != 0) {
            ISOException.throwIt(Sw.BAD_P1P2);
        }
    }

    private void authAdmin(APDU apdu) {
        if (state == STATE_BLANK || !session.hasChallenge()) ISOException.throwIt(Sw.CONDITIONS);
        byte[] buf = apdu.getBuffer();
        session.clearAdminOk();
        if (!session.isPinOk()) vault.clearDek();
        short lc = receive(apdu);
        boolean ok = false;
        try {
            Util.arrayCopyNonAtomic(session.challenge, (short) 0, tmp, (short) 0, (short) 8);
            Util.arrayCopyNonAtomic(cardId, (short) 0, tmp, (short) 8, (short) 8);
            session.clearChallenge();
            if (lc != 16) ISOException.throwIt(Sw.WRONG_LENGTH);
            adminKey.setKey(vault.kAdmin, (short) 0);
            ecb.init(adminKey, Cipher.MODE_ENCRYPT);
            ecb.doFinal(tmp, (short) 0, (short) 16, tmp, (short) 16);
            ok = KeyVault.equalsConstTime(buf, ISO7816.OFFSET_CDATA, tmp, (short) 16, (short) 16);
        } finally {
            adminKey.clearKey();
            Util.arrayFillNonAtomic(tmp, (short) 0, (short) 32, (byte) 0);
        }
        if (!ok) ISOException.throwIt(Sw.NOT_AUTHORIZED);
        if (!vault.unlockWithAdmin()) ISOException.throwIt(Sw.UNKNOWN);
        session.setAdminOk();
    }

    private void setState(APDU apdu) {
        if (!session.isAdminOk()) ISOException.throwIt(Sw.NOT_AUTHORIZED);
        byte to = apdu.getBuffer()[ISO7816.OFFSET_P1];
        if (state == STATE_TERMINATED) ISOException.throwIt(Sw.CARD_TERMINATED);
        if (state == STATE_BLANK) ISOException.throwIt(Sw.CONDITIONS);
        if (to == STATE_ACTIVE) {
            if (state != STATE_LOCKED) ISOException.throwIt(Sw.CONDITIONS);
        } else if (to == STATE_LOCKED) {
            if (state != STATE_ACTIVE) ISOException.throwIt(Sw.CONDITIONS);
        } else if (to != STATE_TERMINATED) {
            ISOException.throwIt(Sw.BAD_P1P2);
        }
        state = to;
        clearTerminal();
    }

    private void personalize(APDU apdu) {
        if (state != STATE_BLANK) ISOException.throwIt(Sw.CONDITIONS);
        byte[] buf = apdu.getBuffer();
        byte step = buf[ISO7816.OFFSET_P1];
        switch (step) {
            case 1: {
                short lc = receive(apdu);
                if ((progress & BIT_IDENTITY) != 0) ISOException.throwIt(Sw.CONDITIONS);
                if (lc != (short) (8 + PIN_LEN + PUK_LEN)) ISOException.throwIt(Sw.WRONG_LENGTH);
                short pinOff = (short) (ISO7816.OFFSET_CDATA + 8);
                short pukOff = (short) (pinOff + PIN_LEN);
                checkDigits(buf, pinOff, PIN_LEN);
                checkDigits(buf, pukOff, PUK_LEN);
                Util.arrayCopy(buf, ISO7816.OFFSET_CDATA, cardId, (short) 0, (short) 8);
                pin.update(buf, pinOff, (byte) PIN_LEN);
                puk.update(buf, pukOff, (byte) PUK_LEN);
                vault.initIdentity(buf, pinOff, pukOff);
                progress |= BIT_IDENTITY;
                break;
            }
            case 2: {
                short lc = receive(apdu);
                if ((progress & BIT_IDENTITY) == 0 || (progress & BIT_KEYS) != 0) ISOException.throwIt(Sw.CONDITIONS);
                if (lc != 32) ISOException.throwIt(Sw.WRONG_LENGTH);
                Util.arrayCopy(buf, ISO7816.OFFSET_CDATA, vault.kAdmin, (short) 0, (short) 16);
                Util.arrayCopy(buf, (short) (ISO7816.OFFSET_CDATA + 16), vault.termMaster, (short) 0, (short) 16);
                progress |= BIT_KEYS;
                break;
            }
            case 3:
                if ((progress & BIT_KEYS) == 0) ISOException.throwIt(Sw.CONDITIONS);
                receiveExact(apdu, TransactionSigner.PART_LENGTH);
                transactions.signer.setIssuerPart(buf[ISO7816.OFFSET_P2], buf, ISO7816.OFFSET_CDATA);
                break;
            case 4:
                if ((progress & BIT_KEYS) == 0) ISOException.throwIt(Sw.CONDITIONS);
                requireParameters(buf, true);
                receiveExact(apdu, (short) 8);
                accessLog.configure(buf, ISO7816.OFFSET_CDATA);
                break;
            case 6:
                if (buf[ISO7816.OFFSET_LC] != 0) ISOException.throwIt(Sw.WRONG_LENGTH);
                if ((progress & FINAL_REQUIRED) != FINAL_REQUIRED) ISOException.throwIt(Sw.CONDITIONS);
                vault.finishAdminWrap();
                rnd.generateData(photoSalt, (short) 0, (short) 8);
                state = STATE_ACTIVE;
                break;
            default:
                ISOException.throwIt(Sw.BAD_P1P2);
        }
    }

    private void requireActive() {
        if (state == STATE_TERMINATED) ISOException.throwIt(Sw.CARD_TERMINATED);
        if (state != STATE_ACTIVE) ISOException.throwIt(Sw.CONDITIONS);
    }

    private void requireDek() {
        if (!(session.isPinOk() || session.isAdminOk()) || !vault.hasDek()) ISOException.throwIt(Sw.NOT_AUTHORIZED);
    }

    private static boolean isAdminField(short code) {
        return code == 1 || code == 3 || code == 5 || code == 6 || code == 7;
    }

    private void checkPinOrThrow(byte[] b, short off) {
        if (pin.getTriesRemaining() == 0) {
            session.clearPinOk();
            if (!session.isAdminOk()) vault.clearDek();
            ISOException.throwIt(Sw.PIN_BLOCKED);
        }
        if (!pin.check(b, off, (byte) PIN_LEN)) {
            byte rem = pin.getTriesRemaining();
            if (rem == 0) {
                session.clearPinOk();
                if (!session.isAdminOk()) vault.clearDek();
            }
            ISOException.throwIt((short) (Sw.WRONG_PIN_BASE | rem));
        }
    }

    private static void checkOrThrow(OwnerPIN p, byte[] b, short off, byte len) {
        if (p.getTriesRemaining() == 0) ISOException.throwIt(Sw.PIN_BLOCKED);
        if (!p.check(b, off, len)) {
            ISOException.throwIt((short) (Sw.WRONG_PIN_BASE | p.getTriesRemaining()));
        }
    }

    private static void checkDigits(byte[] b, short off, short len) {
        for (short i = 0; i < len; i++) {
            byte c = b[(short) (off + i)];
            if (c < 0x30 || c > 0x39) ISOException.throwIt(Sw.BAD_DATA);
        }
    }

    private static void receiveExact(APDU apdu, short len) {
        if ((short) (apdu.getBuffer()[ISO7816.OFFSET_LC] & 0xFF) != len) {
            ISOException.throwIt(Sw.WRONG_LENGTH);
        }
        short got = apdu.setIncomingAndReceive();
        if (apdu.getIncomingLength() != len || apdu.getOffsetCdata() != ISO7816.OFFSET_CDATA) {
            ISOException.throwIt(Sw.WRONG_LENGTH);
        }
        while (got < len) {
            short more = apdu.receiveBytes((short) (ISO7816.OFFSET_CDATA + got));
            if (more <= 0) ISOException.throwIt(Sw.WRONG_LENGTH);
            got += more;
        }
    }

    private short receive(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short got = apdu.setIncomingAndReceive();
        short lc = (short) (buf[ISO7816.OFFSET_LC] & 0xFF);
        while (got < lc) {
            short n = apdu.receiveBytes((short) (ISO7816.OFFSET_CDATA + got));
            if (n <= 0) ISOException.throwIt(Sw.WRONG_LENGTH);
            got += n;
        }
        return lc;
    }
}
