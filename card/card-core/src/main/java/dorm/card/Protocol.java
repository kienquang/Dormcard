package dorm.card;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import javax.smartcardio.CardException;

final class Protocol {
    static final byte[] EMPTY = new byte[0];
    static final int VERIFY_PIN = 0x20;
    static final int CHANGE_PIN = 0x21;
    static final int UNBLOCK_PUK = 0x22;
    static final int SET_FIELD = 0x30;
    static final int GET_FIELD = 0x31;
    static final int WRITE_PHOTO = 0x32;
    static final int READ_PHOTO = 0x33;
    static final int AUTH_ADMIN = 0x73;
    static final int ADMIN_KEY_LENGTH = 16;
    static final int FIELD_MAX_LENGTH = 48;
    static final int GET_STATUS = 0x24;
    static final int LOGOUT = 0x25;
    static final int BALANCE = 0x40;
    static final int PAY = 0x41;
    static final int TOPUP = 0x42;
    static final int ENTER = 0x50;
    static final int EXIT = 0x51;
    static final int GET_LOG = 0x52;
    static final int GET_PUBKEY = 0x53;
    static final int STAGE_TOKEN = 0x54;
    static final int GET_RECEIPT = 0x55;
    static final int GET_CHALLENGE = 0x71;
    static final int AUTH_TERMINAL = 0x72;
    static final int PERSONALIZE = 0x70;
    static final int SET_STATE = 0x80;
    static final int STATE_TERMINATED = 3;
    static final int CARD_ID_LENGTH = 8;
    static final int TERMINAL_PROOF_LENGTH = 32;
    static final int TERMINAL_CHALLENGE_LENGTH = 16;
    static final int RECEIPT_LENGTH = 30;
    static final int TRANSACTION_LENGTH = 13;
    static final int LOG_RECORD_LENGTH = 9;
    static final int RSA_LENGTH = 256;
    static final int RSA_PART = RSA_LENGTH / 2;
    static final long UINT32_MAX = 0xFFFF_FFFFL;
    static final BigInteger RSA_EXPONENT = BigInteger.valueOf(65537);

    private Protocol() { }

    static int u8(int value) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException("Value is outside the unsigned byte range");
        }
        return value;
    }

    static int encodeU32(long value) {
        if (value < 0 || value > UINT32_MAX) {
            throw new IllegalArgumentException("Value is outside the unsigned 32-bit range");
        }
        return (int) value;
    }

    static long readU32(byte[] data, int offset) {
        return Integer.toUnsignedLong(ByteBuffer.wrap(data).getInt(offset));
    }

    static byte[] length(byte[] data, int expected, String name) {
        if (data.length != expected) {
            throw new IllegalArgumentException(name + " must be " + expected + " bytes");
        }
        return data;
    }

    static byte[] digits(char[] value, int expected) {
        if (value.length != expected) {
            throw new IllegalArgumentException("Credential must be " + expected + " digits");
        }
        for (char digit : value) {
            if (digit < '0' || digit > '9') {
                throw new IllegalArgumentException("Credential must contain only ASCII digits");
            }
        }
        byte[] data = new byte[expected];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) value[i];
        }
        return data;
    }

    static byte[] modulus(RSAPublicKey key) {
        BigInteger modulus = key.getModulus();
        if (modulus.bitLength() != RSA_LENGTH * 8 || !modulus.testBit(0)
                || !RSA_EXPONENT.equals(key.getPublicExponent())) {
            throw new IllegalArgumentException("Expected an RSA-2048 key with exponent 65537");
        }
        byte[] encoded = modulus.toByteArray();
        return Arrays.copyOfRange(encoded, encoded.length - RSA_LENGTH, encoded.length);
    }

    static RSAPublicKey publicKey(byte[] modulus) throws CardException {
        if (modulus.length != RSA_LENGTH || (modulus[0] & 0x80) == 0 || (modulus[RSA_LENGTH - 1] & 1) == 0) {
            throw new CardException("Expected an RSA-2048 public key from the card");
        }
        try {
            RSAPublicKeySpec spec = new RSAPublicKeySpec(new BigInteger(1, modulus), RSA_EXPONENT);
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (GeneralSecurityException e) {
            throw new CardException("Invalid card public key", e);
        }
    }

    static byte[] part(byte[] data, int partIndex) {
        int start = partIndex * RSA_PART;
        return Arrays.copyOfRange(data, start, start + RSA_PART);
    }
}
