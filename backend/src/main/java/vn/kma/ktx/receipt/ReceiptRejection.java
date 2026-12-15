package vn.kma.ktx.receipt;

/** Ly do tu choi bien nhan; ten hang so la ma loi `code` cua API. */
public enum ReceiptRejection {
    INVALID_AMOUNT,
    INVALID_SERVICE,
    BAD_SIGNATURE,
    COUNTER_REPLAY,
    COUNTER_MISSING,
    TIMESTAMP_BACKWARDS,
    TERMINAL_NOT_ALLOWED,
    CARD_BLACKLISTED,
    CARD_NOT_ACTIVE,
    BALANCE_MISMATCH
}
