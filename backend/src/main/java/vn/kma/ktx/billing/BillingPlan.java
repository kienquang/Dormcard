package vn.kma.ktx.billing;

import java.util.List;

/**
 * Cac khoan se tao cho mot ky va nhung cho bi bo qua. Xem truoc va tao that dung chung ke hoach nay nen so lieu khop
 * nhau. alreadyInvoiced: loai cua tung khoan da co tu lan tao truoc.
 */
public record BillingPlan(List<Line> lines, List<Issue> issues, List<String> alreadyInvoiced) {
    public record Line(long studentId, String kind, long amount, InvoiceDetail detail) {
    }

    /** reason la ma on dinh, giao dien tu dich. */
    public record Issue(String roomCode, String kind, String reason) {
    }

    public static final String NO_READING = "NO_READING";
    public static final String NO_PREVIOUS_READING = "NO_PREVIOUS_READING";
    public static final String NO_OCCUPANT = "NO_OCCUPANT";
    public static final String NO_USAGE = "NO_USAGE";
    public static final String NO_TARIFF = "NO_TARIFF";
    public static final String AMOUNT_TOO_LARGE = "AMOUNT_TOO_LARGE";
    public static final String NO_ROOM_FEE = "NO_ROOM_FEE";
    public static final String CONTRACT_ENDED = "CONTRACT_ENDED";
}
