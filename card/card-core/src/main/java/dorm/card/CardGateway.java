package dorm.card;

import static dorm.card.Protocol.*;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;

public final class CardGateway {
    private static final ConcurrentHashMap<Object, SessionLock> LOCKS = new ConcurrentHashMap<>();
    private final CardTransport transport;

    public CardGateway(CardTransport transport) {
        this.transport = Objects.requireNonNull(transport);
    }

    @FunctionalInterface
    public interface SessionWork<T> {
        T run(Session session) throws CardException;
    }

    /** Serializes a complete SELECT/authenticate/operate sequence at the transport's endpoint. */
    public <T> T withSession(String endpoint, SessionWork<T> work) throws CardException {
        Objects.requireNonNull(endpoint);
        Objects.requireNonNull(work);
        Object key = Objects.requireNonNull(transport.sessionKey(endpoint));
        SessionLock lock = LOCKS.compute(key, (ignored, current) -> {
            SessionLock result = current == null ? new SessionLock() : current;
            result.users++;
            return result;
        });

        try {
            if (lock.gate.isHeldByCurrentThread()) {
                throw new IllegalStateException("This thread already has a session for this card");
            }
            try {
                lock.gate.lockInterruptibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CardException("Interrupted while waiting for the card session", e);
            }
            try (CardTransport.Connection connection = transport.open(endpoint);
                    Session session = new Session(connection)) {
                return work.run(session);
            } finally {
                lock.gate.unlock();
            }
        } finally {
            LOCKS.computeIfPresent(key, (ignored, current) -> --current.users == 0 ? null : current);
        }
    }

    private static final class SessionLock {
        private final ReentrantLock gate = new ReentrantLock(true);
        private int users;
    }

    public enum TerminalRole {
        GATE(1), CASHIER(2);

        private final int code;

        TerminalRole(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }
    }

    public record CardStatus(int state, int pinTries, int pukTries, byte[] cardId, int version) {
        public CardStatus {
            cardId = length(cardId, CARD_ID_LENGTH, "Card ID").clone();
        }

        @Override
        public byte[] cardId() {
            return cardId.clone();
        }
    }

    public record Balance(long amount, long counter) { }

    public record AccessRecord(long unixSeconds, int type, long terminalId) { }

    public record AccessPolicy(long expiresUnixSeconds, int startMinute, int endMinute) {
        public AccessPolicy {
            encodeU32(expiresUnixSeconds);
            if (expiresUnixSeconds == 0 || startMinute < 0 || startMinute >= 1440
                    || endMinute < 0 || endMinute >= 1440) {
                throw new IllegalArgumentException("Invalid access policy");
            }
        }

        private byte[] encode() {
            return ByteBuffer.allocate(8).putInt(encodeU32(expiresUnixSeconds))
                    .putShort((short) startMinute).putShort((short) endMinute).array();
        }
    }

    public record Receipt(byte[] body, byte[] signature) {
        public Receipt {
            body = length(body, RECEIPT_LENGTH, "Receipt body").clone();
            signature = length(signature, RSA_LENGTH, "Receipt signature").clone();
        }

        @Override
        public byte[] body() {
            return body.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }

        public byte[] cardId() { return Arrays.copyOf(body, CARD_ID_LENGTH); }
        public long counter() { return readU32(body, 8); }
        public int type() { return Byte.toUnsignedInt(body[12]); }
        public long amount() { return readU32(body, 13); }
        public int service() { return Byte.toUnsignedInt(body[17]); }
        public long unixSeconds() { return readU32(body, 18); }
        public long terminalId() { return readU32(body, 22); }
        public long remainingBalance() { return readU32(body, 26); }
    }

    public static final class Session implements AutoCloseable {
        private final CardTransport.Connection connection;
        private final Thread owner = Thread.currentThread();
        private boolean closed;

        private Session(CardTransport.Connection connection) throws CardException {
            this.connection = connection;
            exchange(ApduBuilder.select());
            logout();
        }

        public CardStatus status() throws CardException {
            byte[] data = command(GET_STATUS, 0, 0, EMPTY, 12);
            return new CardStatus(Byte.toUnsignedInt(data[0]), Byte.toUnsignedInt(data[1]),
                    Byte.toUnsignedInt(data[2]), Arrays.copyOfRange(data, 3, 11), Byte.toUnsignedInt(data[11]));
        }

        public void verifyPin(char[] pin) throws CardException {
            sendCredential(VERIFY_PIN, digits(pin, 6));
        }

        private void sendCredential(int ins, byte[] data) throws CardException {
            try {
                command(ins, 0, 0, data, 0);
            } finally {
                Arrays.fill(data, (byte) 0);
            }
        }

        /** Doi PIN: phai da nhap dung PIN cu trong phien nay; the kiem tra lai PIN cu va tru so lan thu neu sai. */
        public void changePin(char[] oldPin, char[] newPin) throws CardException {
            byte[] oldDigits = digits(oldPin, 6);
            byte[] newDigits = digits(newPin, 6);
            try {
                sendCredential(CHANGE_PIN, ByteBuffer.allocate(12).put(oldDigits).put(newDigits).array());
            } finally {
                Arrays.fill(oldDigits, (byte) 0);
                Arrays.fill(newDigits, (byte) 0);
            }
        }

        /** Mo khoa PIN bang PUK va dat PIN moi. */
        public void unblockWithPuk(char[] puk, char[] newPin) throws CardException {
            byte[] pukDigits = digits(puk, 8);
            byte[] newDigits = digits(newPin, 6);
            try {
                sendCredential(UNBLOCK_PUK, ByteBuffer.allocate(14).put(pukDigits).put(newDigits).array());
            } finally {
                Arrays.fill(pukDigits, (byte) 0);
                Arrays.fill(newDigits, (byte) 0);
            }
        }

        /** Xac thuc quan tri: lay thu thach (lenh 71, P1 = 0) roi gui AES-ECB(adminKey, challenge || cardId) (lenh 73). */
        public void authenticateAdmin(byte[] adminKey) throws CardException {
            length(adminKey, ADMIN_KEY_LENGTH, "Admin key");
            byte[] cardId = status().cardId();
            byte[] challenge = command(GET_CHALLENGE, 0, 0, EMPTY, 8);
            byte[] block = ByteBuffer.allocate(16).put(challenge).put(cardId).array();
            byte[] response = null;
            try {
                Cipher aes = Cipher.getInstance("AES/ECB/NoPadding");
                aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(adminKey, "AES"));
                response = aes.doFinal(block);
                command(AUTH_ADMIN, 0, 0, response, 0);
            } catch (GeneralSecurityException e) {
                throw new CardException("Could not compute admin challenge response", e);
            } finally {
                Arrays.fill(block, (byte) 0);
                if (response != null) Arrays.fill(response, (byte) 0);
            }
        }

        /** Huy the vinh vien (lenh 80, P1 = 3); can xac thuc quan tri truoc. */
        public void terminate() throws CardException {
            command(SET_STATE, STATE_TERMINATED, 0, EMPTY, 0);
        }

        /** Ghi mot truong ho so (ma 1..7). Truong 1, 3, 5, 6, 7 can xac thuc quan tri; truong 2, 4 can PIN. */
        public void setField(int code, byte[] value) throws CardException {
            if (value.length > FIELD_MAX_LENGTH) {
                throw new IllegalArgumentException("Field value is too long");
            }
            command(SET_FIELD, u8(code), 0, value, 0);
        }

        /** Doc mot truong ho so; can PIN. Truong chua ghi tra ve mang rong. */
        public byte[] getField(int code) throws CardException {
            return exchange(ApduBuilder.command(GET_FIELD, u8(code), 0, EMPTY, 256)).clone();
        }

        /** Anh toi da tren the va so byte moi lenh (khop applet; vi tri phai la boi so cua 16). */
        public static final int PHOTO_MAX_LENGTH = 4096;
        private static final int PHOTO_CHUNK = 192;

        /** Ghi anh moi (ghi tu vi tri 0 la thay anh cu); can PIN hoac xac thuc quan tri. */
        public void writePhoto(byte[] image) throws CardException {
            if (image.length == 0 || image.length > PHOTO_MAX_LENGTH) {
                throw new IllegalArgumentException("Photo must be 1.." + PHOTO_MAX_LENGTH + " bytes");
            }
            for (int offset = 0; offset < image.length; offset += PHOTO_CHUNK) {
                byte[] chunk = Arrays.copyOfRange(image, offset, Math.min(offset + PHOTO_CHUNK, image.length));
                command(WRITE_PHOTO, offset >> 8, offset & 0xFF, chunk, 0);
            }
        }

        /** Doc anh tren the; the chua co anh tra ve mang rong. */
        public byte[] readPhoto() throws CardException {
            ByteArrayOutputStream image = new ByteArrayOutputStream();
            int offset = 0;
            byte[] chunk;
            do {
                chunk = exchange(ApduBuilder.command(READ_PHOTO, offset >> 8, offset & 0xFF, EMPTY, PHOTO_CHUNK));
                image.writeBytes(chunk);
                offset += chunk.length;
            } while (chunk.length == PHOTO_CHUNK && offset < PHOTO_MAX_LENGTH);
            return image.toByteArray();
        }

        public void logout() throws CardException {
            command(LOGOUT, 0, 0, EMPTY, 0);
        }

        public Balance balance() throws CardException {
            byte[] data = command(BALANCE, 0, 0, EMPTY, 8);
            return new Balance(readU32(data, 0), readU32(data, 4));
        }

        public void authenticateTerminal(TerminalRole role, long terminalId, byte[] terminalKey)
                throws CardException {
            Objects.requireNonNull(role);
            byte[] id = ByteBuffer.allocate(4).putInt(encodeU32(terminalId)).array();
            length(terminalKey, TERMINAL_PROOF_LENGTH, "Terminal key");
            byte[] cardId = status().cardId();
            byte[] nonce = command(GET_CHALLENGE, 1, 0, EMPTY, TERMINAL_CHALLENGE_LENGTH);
            byte[] proof = TerminalMac.proof(terminalKey, cardId, role.code(), id, nonce);
            byte[] payload = ByteBuffer.allocate(1 + id.length + proof.length)
                    .put((byte) role.code()).put(id).put(proof).array();
            command(AUTH_TERMINAL, 0, 0, payload, 0);
        }

        public Receipt pay(long nextCounter, long amount, int service, long unixSeconds) throws CardException {
            byte[] transaction = transaction(nextCounter, amount, service, unixSeconds);
            return completeTransaction(PAY, transaction);
        }

        public Receipt topUp(long nextCounter, long amount, int service, long unixSeconds, byte[] token)
                throws CardException {
            byte[] transaction = transaction(nextCounter, amount, service, unixSeconds);
            length(token, RSA_LENGTH, "Top-up token");
            for (int part = 0; part < 2; part++) {
                command(STAGE_TOKEN, part, 0, part(token, part), 0);
            }
            return completeTransaction(TOPUP, transaction);
        }

        private static byte[] transaction(long nextCounter, long amount, int service, long unixSeconds) {
            if (nextCounter == 0 || amount == 0) {
                throw new IllegalArgumentException("Counter and amount must be positive");
            }
            return ByteBuffer.allocate(TRANSACTION_LENGTH).putInt(encodeU32(nextCounter))
                    .putInt(encodeU32(amount)).put((byte) u8(service)).putInt(encodeU32(unixSeconds)).array();
        }

        private Receipt completeTransaction(int ins, byte[] transaction) throws CardException {
            byte[] body = command(ins, 0, 0, transaction, RECEIPT_LENGTH);
            int type = ins == PAY ? 1 : 2;
            if (body[12] != type || !Arrays.equals(body, 8, 12, transaction, 0, 4)
                    || !Arrays.equals(body, 13, 22, transaction, 4, 13)) {
                throw new CardException("Card receipt does not match the submitted transaction");
            }
            return new Receipt(body, readRsa(GET_RECEIPT));
        }

        public Receipt lastReceipt() throws CardException {
            return new Receipt(command(GET_RECEIPT, 2, 0, EMPTY, RECEIPT_LENGTH), readRsa(GET_RECEIPT));
        }

        public RSAPublicKey publicKey() throws CardException {
            return Protocol.publicKey(readRsa(GET_PUBKEY));
        }

        private byte[] readRsa(int ins) throws CardException {
            return ByteBuffer.allocate(RSA_LENGTH).put(command(ins, 0, 0, EMPTY, RSA_PART))
                    .put(command(ins, 1, 0, EMPTY, RSA_PART)).array();
        }

        public void enter(long unixSeconds) throws CardException {
            access(ENTER, unixSeconds);
        }

        public void exit(long unixSeconds) throws CardException {
            access(EXIT, unixSeconds);
        }

        private void access(int ins, long unixSeconds) throws CardException {
            byte[] data = ByteBuffer.allocate(4).putInt(encodeU32(unixSeconds)).array();
            command(ins, 0, 0, data, 0);
        }

        public Optional<AccessRecord> accessLog(int index) throws CardException {
            if (index < 0 || index >= 20) {
                throw new IllegalArgumentException("Access log index must be between 0 and 19");
            }
            byte[] data;
            try {
                data = command(GET_LOG, index, 0, EMPTY, LOG_RECORD_LENGTH);
            } catch (CardCommandException e) {
                if (e.statusWord() == StatusWords.RECORD_NOT_FOUND) {
                    return Optional.empty();
                }
                throw e;
            }
            int type = Byte.toUnsignedInt(data[4]);
            if (type != 1 && type != 2) {
                throw new CardException("Unknown access log operation");
            }
            return Optional.of(new AccessRecord(readU32(data, 0), type, readU32(data, 5)));
        }

        public void personalize(byte[] cardId, char[] pin, char[] puk, byte[] adminKey, byte[] terminalMaster,
                RSAPublicKey issuerKey, AccessPolicy accessPolicy) throws CardException {
            length(adminKey, 16, "Admin key");
            length(terminalMaster, 16, "Terminal master key");
            byte[] modulus = issuerKey == null ? null : Protocol.modulus(issuerKey);
            personalizeIdentity(cardId, pin, puk);
            personalizeKeys(adminKey, terminalMaster);
            if (modulus != null) {
                command(PERSONALIZE, 3, 0, part(modulus, 0), 0);
                command(PERSONALIZE, 3, 1, part(modulus, 1), 0);
            }
            if (accessPolicy != null) {
                personalizeAccessPolicy(accessPolicy);
            }
            activate();
        }

        public void personalizeIdentity(byte[] cardId, char[] pin, char[] puk) throws CardException {
            length(cardId, CARD_ID_LENGTH, "Card ID");
            byte[] pinData = digits(pin, 6);
            try {
                byte[] pukData = digits(puk, 8);
                try {
                    byte[] identity = ByteBuffer.allocate(22).put(cardId).put(pinData).put(pukData).array();
                    sendPersonalization(1, identity);
                } finally {
                    Arrays.fill(pukData, (byte) 0);
                }
            } finally {
                Arrays.fill(pinData, (byte) 0);
            }
        }

        public void personalizeKeys(byte[] adminKey, byte[] terminalMaster) throws CardException {
            length(adminKey, 16, "Admin key");
            length(terminalMaster, 16, "Terminal master key");
            sendPersonalization(2, ByteBuffer.allocate(32).put(adminKey).put(terminalMaster).array());
        }

        public void personalizeIssuerPart(RSAPublicKey issuerKey, int index) throws CardException {
            if (index != 0 && index != 1) {
                throw new IllegalArgumentException("Issuer key part index must be 0 or 1");
            }
            command(PERSONALIZE, 3, index, part(Protocol.modulus(issuerKey), index), 0);
        }

        public void personalizeAccessPolicy(AccessPolicy accessPolicy) throws CardException {
            command(PERSONALIZE, 4, 0, accessPolicy.encode(), 0);
        }

        public void activate() throws CardException {
            command(PERSONALIZE, 6, 0, EMPTY, 0);
        }

        private void sendPersonalization(int step, byte[] data) throws CardException {
            try {
                command(PERSONALIZE, step, 0, data, 0);
            } finally {
                Arrays.fill(data, (byte) 0);
            }
        }

        private byte[] command(int ins, int p1, int p2, byte[] data, int expectedLength) throws CardException {
            byte[] response = exchange(ApduBuilder.command(ins, p1, p2, data, expectedLength));
            if (response.length != expectedLength) {
                throw new CardException("Unexpected response length for card command %02X".formatted(ins));
            }
            return response;
        }

        private byte[] exchange(CommandAPDU command) throws CardException {
            if (closed || Thread.currentThread() != owner) {
                throw new IllegalStateException("Card sessions may be used only by their owning callback");
            }
            ResponseAPDU response = connection.transmit(command);
            if (response.getSW() != StatusWords.OK) {
                throw new CardCommandException(command.getINS(), response.getSW());
            }
            return response.getData();
        }

        @Override
        public void close() throws CardException {
            if (Thread.currentThread() != owner) {
                throw new IllegalStateException("Card sessions may be closed only by their owning callback");
            }
            if (closed) return;
            try {
                logout();
            } finally {
                closed = true;
            }
        }
    }
}
