package vn.kma.ktx.card;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;

/**
 * Ma the 8 byte sinh theo ma sinh vien: 6 byte dau la ban bam SHA-256 cua ma sinh vien (viet hoa), 2 byte cuoi la
 * lan cap the thu may cua sinh vien do (0001, 0002, ...). Cung mot sinh vien luon ra cung phan dau, con cap lai the
 * sau khi huy thi doi phan cuoi nen khong trung ma cu.
 */
public final class CardIds {
    public static final int LENGTH = 8;
    public static final int MAX_SEQUENCE = 0xFFFF;
    private static final int PREFIX_LENGTH = 6;

    private CardIds() {
    }

    public static byte[] of(String studentCode, int sequence) {
        if (sequence < 1 || sequence > MAX_SEQUENCE) {
            throw new IllegalArgumentException("Lan cap the phai tu 1 den " + MAX_SEQUENCE);
        }
        byte[] digest = sha256(studentCode.trim().toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        byte[] id = Arrays.copyOf(digest, LENGTH);
        id[PREFIX_LENGTH] = (byte) (sequence >> 8);
        id[PREFIX_LENGTH + 1] = (byte) sequence;
        return id;
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK thieu SHA-256", e);
        }
    }
}
