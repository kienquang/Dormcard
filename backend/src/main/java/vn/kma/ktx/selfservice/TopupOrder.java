package vn.kma.ktx.selfservice;

import java.time.Instant;

/** Lenh nap tien online (sourceCard khac null: chuyen so du tu the da huy): tien chi vao chip o lan quet the sau khi da xac nhan thanh toan. */
public record TopupOrder(long id, long studentId, String studentCode, String fullName, long amount, String status,
        String appliedCard, Instant createdAt, String sourceCard) {
    public static final String WAITING_PAYMENT = "WAITING_PAYMENT";
    public static final String PAID = "PAID";
    public static final String APPLYING = "APPLYING";
    public static final String APPLIED = "APPLIED";
    public static final String CANCELLED = "CANCELLED";
}
