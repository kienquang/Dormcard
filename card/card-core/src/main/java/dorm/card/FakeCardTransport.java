package dorm.card;

import static dorm.card.Protocol.*;
import static dorm.card.StatusWords.*;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.SignatureException;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;

/** One in-memory card for developing without applet binaries, a simulator or a reader. */
public final class FakeCardTransport implements CardTransport {
    private static final int BLANK = 0;
    private static final int ACTIVE = 1;
    private static final int GATE = 1;
    private static final int CASHIER = 2;
    private static final int WRONG_APPLET = 0x6A82;
    private static final byte[] TOKEN_TAG = {'D', 'C', 'T', '1'};

    private final SecureRandom random = new SecureRandom();
    private final byte[] cardId = new byte[CARD_ID_LENGTH];
    private final byte[] pin = new byte[6];
    private final byte[] terminalMaster = new byte[16];
    private final byte[] issuerModulus = new byte[RSA_LENGTH];
    private final Deque<byte[]> records = new ArrayDeque<>();
    private final byte[] tokenSignature = new byte[RSA_LENGTH];

    private boolean connected;
    private boolean selected;
    private int cardState = BLANK;
    private boolean identitySet;
    private boolean keysSet;
    private boolean issuerPartStaged;
    private RSAPublicKey issuer;
    private KeyPair signingKey;
    private byte[] accessPolicy;
    private int pinTries = 3;
    private boolean pinValidated;
    private byte[] nonce;
    private int terminalRole;
    private byte[] terminalId;
    private int tokenParts;
    private long balance;
    private long counter;
    private byte[] receipt;
    private byte[] receiptSignature;

    @Override
    public Object sessionKey(String endpoint) {
        return this;
    }

    @Override
    public synchronized Connection open(String endpoint) throws CardException {
        if (connected) {
            throw new CardException("The fake card is already connected");
        }
        connected = true;
        return new Connection() {
            private boolean closed;

            @Override
            public ResponseAPDU transmit(CommandAPDU command) throws CardException {
                synchronized (FakeCardTransport.this) {
                    if (closed) {
                        throw new CardException("The fake card connection is closed");
                    }
                    return dispatch(command);
                }
            }

            @Override
            public void close() {
                synchronized (FakeCardTransport.this) {
                    if (closed) return;
                    closed = true;
                    connected = false;
                    selected = false;
                    clearSession();
                }
            }
        };
    }

    private ResponseAPDU dispatch(CommandAPDU command) throws CardException {
        try {
            byte[] data = process(command);
            return response(data, OK);
        } catch (CardCommandException e) {
            return response(EMPTY, e.statusWord());
        }
    }

    private static ResponseAPDU response(byte[] data, int status) {
        return new ResponseAPDU(ByteBuffer.allocate(data.length + 2).put(data).putShort((short) status).array());
    }

    private byte[] process(CommandAPDU command) throws CardException {
        int ins = command.getINS();
        int p1 = command.getP1();
        int p2 = command.getP2();
        byte[] data = command.getData();
        if (command.getCLA() == 0 && ins == 0xA4 && p1 == 4 && p2 == 0) {
            selected = Arrays.equals(data, ApduBuilder.aid());
            require(selected, ins, WRONG_APPLET);
            clearSession();
            return EMPTY;
        }
        require(selected, ins, CONDITIONS);
        require(command.getCLA() == ApduBuilder.CLA, ins, CLA_NOT_SUPPORTED);
        return switch (ins) {
            case GET_STATUS -> ByteBuffer.allocate(12).put((byte) cardState).put((byte) pinTries)
                    .put((byte) 10).put(cardId).put((byte) 1).array();
            case LOGOUT -> {
                clearSession();
                yield EMPTY;
            }
            case VERIFY_PIN -> verifyPin(data);
            case BALANCE -> {
                active(ins);
                require(pinValidated || terminalRole == CASHIER, ins, NOT_AUTHORIZED);
                yield ByteBuffer.allocate(8).putInt((int) balance).putInt((int) counter).array();
            }
            case GET_CHALLENGE -> issueChallenge(p1, p2);
            case AUTH_TERMINAL -> authenticateTerminal(p1, p2, data);
            case PAY, TOPUP -> transact(ins, data);
            case GET_PUBKEY -> cardPublicKeyPart(p1, p2);
            case STAGE_TOKEN -> stageToken(p1, p2, data);
            case GET_RECEIPT -> readReceipt(p1, p2);
            case ENTER, EXIT -> access(ins, data);
            case GET_LOG -> accessLog(p1, p2);
            case PERSONALIZE -> personalize(p1, p2, data);
            default -> throw new CardCommandException(ins, INS_NOT_SUPPORTED);
        };
    }

    private void clearSession() {
        pinValidated = false;
        nonce = null;
        terminalRole = 0;
        terminalId = null;
        clearToken();
    }

    private void clearToken() {
        tokenParts = 0;
        Arrays.fill(tokenSignature, (byte) 0);
    }

    private byte[] verifyPin(byte[] data) throws CardException {
        active(VERIFY_PIN);
        credentialFormat(VERIFY_PIN, data, pin.length);
        require(pinTries > 0, VERIFY_PIN, PIN_BLOCKED);
        pinValidated = Arrays.equals(pin, data);
        if (!pinValidated) {
            throw new CardCommandException(VERIFY_PIN, WRONG_PIN_BASE | --pinTries);
        }
        pinTries = 3;
        return EMPTY;
    }


    private static void credentialFormat(int ins, byte[] data, int expected) throws CardException {
        require(data.length == expected, ins, WRONG_LENGTH);
        for (byte digit : data) {
            require(digit >= '0' && digit <= '9', ins, BAD_DATA);
        }
    }

    private byte[] issueChallenge(int p1, int p2) throws CardException {
        active(GET_CHALLENGE);
        require(p1 == 1 && p2 == 0, GET_CHALLENGE, BAD_P1P2);
        terminalRole = 0;
        terminalId = null;
        clearToken();
        nonce = new byte[TERMINAL_CHALLENGE_LENGTH];
        random.nextBytes(nonce);
        return nonce;
    }

    private byte[] authenticateTerminal(int p1, int p2, byte[] data) throws CardException {
        active(AUTH_TERMINAL);
        require(p1 == 0 && p2 == 0, AUTH_TERMINAL, BAD_P1P2);
        byte[] challenge = nonce;
        nonce = null;
        terminalRole = 0;
        terminalId = null;
        clearToken();
        require(challenge != null, AUTH_TERMINAL, CONDITIONS);
        require(data.length == 37, AUTH_TERMINAL, WRONG_LENGTH);
        int role = Byte.toUnsignedInt(data[0]);
        require(role == GATE || role == CASHIER, AUTH_TERMINAL, NOT_AUTHORIZED);
        byte[] id = Arrays.copyOfRange(data, 1, 5);
        byte[] key = TerminalMac.derive(terminalMaster, role, id);
        try {
            byte[] expected = TerminalMac.proof(key, cardId, role, id, challenge);
            require(MessageDigest.isEqual(expected, Arrays.copyOfRange(data, 5, data.length)),
                    AUTH_TERMINAL, NOT_AUTHORIZED);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
        terminalRole = role;
        terminalId = id;
        return EMPTY;
    }

    private byte[] cardPublicKeyPart(int p1, int p2) throws CardException {
        active(GET_PUBKEY);
        require(p1 < 2 && p2 == 0, GET_PUBKEY, BAD_P1P2);
        return part(modulus((RSAPublicKey) signingKey().getPublic()), p1);
    }

    private KeyPair signingKey() throws CardException {
        if (signingKey == null) {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                signingKey = generator.generateKeyPair();
            } catch (GeneralSecurityException e) {
                throw new CardException("Could not generate a fake card signing key", e);
            }
        }
        return signingKey;
    }

    private byte[] stageToken(int p1, int p2, byte[] data) throws CardException {
        active(STAGE_TOKEN);
        require(terminalRole == CASHIER, STAGE_TOKEN, NOT_AUTHORIZED);
        require(p1 < 2 && p2 == 0, STAGE_TOKEN, BAD_P1P2);
        require(data.length == RSA_PART, STAGE_TOKEN, WRONG_LENGTH);
        if (p1 == 0) clearToken();
        require(p1 == tokenParts, STAGE_TOKEN, CONDITIONS);
        System.arraycopy(data, 0, tokenSignature, p1 * RSA_PART, RSA_PART);
        tokenParts++;
        return EMPTY;
    }

    private byte[] transact(int ins, byte[] data) throws CardException {
        active(ins);
        boolean payment = ins == PAY;
        require(terminalRole == CASHIER, ins, NOT_AUTHORIZED);
        try {
            require(!payment || pinValidated, ins, NOT_AUTHORIZED);
            require(data.length == TRANSACTION_LENGTH, ins, WRONG_LENGTH);
            if (!payment) {
                require(issuer != null && tokenParts == 2, ins, CONDITIONS);
                require(verifyToken(data), ins, NOT_AUTHORIZED);
            }
            long nextCounter = readU32(data, 0);
            long amount = readU32(data, 4);
            require(nextCounter == counter + 1, ins, CONDITIONS);
            require(amount > 0, ins, BAD_DATA);
            long nextBalance = payment ? balance - amount : balance + amount;
            require(nextBalance >= 0, ins, NO_FUNDS);
            require(nextBalance <= UINT32_MAX, ins, BAD_DATA);
            byte[] body = ByteBuffer.allocate(RECEIPT_LENGTH).put(cardId).put(data, 0, 4)
                    .put((byte) (payment ? 1 : 2)).put(data, 4, 9).put(terminalId).putInt((int) nextBalance).array();
            byte[] signed = sign(body);
            balance = nextBalance;
            counter = nextCounter;
            receipt = body;
            receiptSignature = signed;
            return body;
        } finally {
            clearToken();
        }
    }

    private boolean verifyToken(byte[] transaction) throws CardException {
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(issuer);
            verifier.update(TOKEN_TAG);
            verifier.update(cardId);
            verifier.update(transaction);
            verifier.update(terminalId);
            try {
                return verifier.verify(tokenSignature);
            } catch (SignatureException invalidSignature) {
                return false;
            }
        } catch (GeneralSecurityException e) {
            throw new CardException("Could not verify the fake card's top-up token", e);
        }
    }

    private byte[] sign(byte[] body) throws CardException {
        try {
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(signingKey().getPrivate());
            signer.update(body);
            return signer.sign();
        } catch (GeneralSecurityException e) {
            throw new CardException("Could not sign the fake card's receipt", e);
        }
    }

    private byte[] readReceipt(int p1, int p2) throws CardException {
        active(GET_RECEIPT);
        require(p1 <= 2 && p2 == 0, GET_RECEIPT, BAD_P1P2);
        require(terminalRole == CASHIER, GET_RECEIPT, NOT_AUTHORIZED);
        require(receipt != null, GET_RECEIPT, CONDITIONS);
        require(Arrays.equals(receipt, 22, 26, terminalId, 0, 4), GET_RECEIPT, NOT_AUTHORIZED);
        return p1 == 2 ? receipt : part(receiptSignature, p1);
    }

    private byte[] access(int ins, byte[] data) throws CardException {
        active(ins);
        require(terminalRole == GATE, ins, NOT_AUTHORIZED);
        require(data.length == 4, ins, WRONG_LENGTH);
        require(accessPolicy != null, ins, CONDITIONS);
        long timestamp = readU32(data, 0);
        require(timestamp < readU32(accessPolicy, 0), ins, CARD_EXPIRED);
        byte[] newest = records.peekFirst();
        require(newest == null || timestamp >= readU32(newest, 0), ins, TIME_REGRESSION);
        int localMinute = (int) ((timestamp / 60 + 420) % 1440);
        int start = Short.toUnsignedInt(ByteBuffer.wrap(accessPolicy).getShort(4));
        int end = Short.toUnsignedInt(ByteBuffer.wrap(accessPolicy).getShort(6));
        boolean curfew = start <= end ? localMinute >= start && localMinute < end
                : localMinute >= start || localMinute < end;
        require(ins == EXIT || !curfew, ins, CONDITIONS);
        if (records.size() == 20) records.removeLast();
        records.addFirst(ByteBuffer.allocate(LOG_RECORD_LENGTH).put(data)
                .put((byte) (ins == ENTER ? 1 : 2)).put(terminalId).array());
        return EMPTY;
    }

    private byte[] accessLog(int index, int p2) throws CardException {
        active(GET_LOG);
        require(terminalRole == GATE, GET_LOG, NOT_AUTHORIZED);
        require(p2 == 0, GET_LOG, BAD_P1P2);
        require(index < records.size(), GET_LOG, RECORD_NOT_FOUND);
        return records.stream().skip(index).findFirst().orElseThrow();
    }

    private byte[] personalize(int step, int p2, byte[] data) throws CardException {
        require(cardState == BLANK, PERSONALIZE, CONDITIONS);
        switch (step) {
            case 1 -> {
                require(!identitySet, PERSONALIZE, CONDITIONS);
                require(data.length == 22, PERSONALIZE, WRONG_LENGTH);
                credentialFormat(PERSONALIZE, Arrays.copyOfRange(data, 8, 22), 14);
                System.arraycopy(data, 0, cardId, 0, cardId.length);
                System.arraycopy(data, 8, pin, 0, pin.length);
                identitySet = true;
            }
            case 2 -> {
                require(identitySet && !keysSet, PERSONALIZE, CONDITIONS);
                require(data.length == 32, PERSONALIZE, WRONG_LENGTH);
                System.arraycopy(data, 16, terminalMaster, 0, terminalMaster.length);
                keysSet = true;
            }
            case 3 -> {
                require(keysSet && issuer == null, PERSONALIZE, CONDITIONS);
                require(p2 < 2, PERSONALIZE, BAD_P1P2);
                require(data.length == RSA_PART, PERSONALIZE, WRONG_LENGTH);
                require(p2 == (issuerPartStaged ? 1 : 0), PERSONALIZE, CONDITIONS);
                require(p2 == 0 ? data[0] < 0 : (data[RSA_PART - 1] & 1) == 1, PERSONALIZE, BAD_DATA);
                System.arraycopy(data, 0, issuerModulus, p2 * RSA_PART, RSA_PART);
                if (p2 == 0) {
                    issuerPartStaged = true;
                } else {
                    issuer = Protocol.publicKey(issuerModulus);
                    issuerPartStaged = false;
                }
            }
            case 4 -> {
                require(keysSet, PERSONALIZE, CONDITIONS);
                require(p2 == 0, PERSONALIZE, BAD_P1P2);
                require(data.length == 8, PERSONALIZE, WRONG_LENGTH);
                ByteBuffer policy = ByteBuffer.wrap(data);
                require(policy.getInt() != 0 && Short.toUnsignedInt(policy.getShort()) < 1440
                        && Short.toUnsignedInt(policy.getShort()) < 1440, PERSONALIZE, BAD_DATA);
                accessPolicy = data;
            }
            case 6 -> {
                require(data.length == 0, PERSONALIZE, WRONG_LENGTH);
                require(identitySet && keysSet, PERSONALIZE, CONDITIONS);
                cardState = ACTIVE;
            }
            default -> throw new CardCommandException(PERSONALIZE, BAD_P1P2);
        }
        return EMPTY;
    }

    private void active(int ins) throws CardCommandException {
        require(cardState == ACTIVE, ins, CONDITIONS);
    }

    private static void require(boolean condition, int ins, int sw) throws CardCommandException {
        if (!condition) throw new CardCommandException(ins, sw);
    }
}
