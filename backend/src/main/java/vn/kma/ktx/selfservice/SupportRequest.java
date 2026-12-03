package vn.kma.ktx.selfservice;

import java.time.Instant;

/** Yeu cau ho tro cua sinh vien. type va status la ma on dinh, man hinh tu doi ra chu. */
public record SupportRequest(long id, long studentId, String studentCode, String fullName, String type, String note,
        String status, String response, Instant createdAt) {
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String DONE = "DONE";
}
