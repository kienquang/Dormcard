package vn.kma.ktx.receipt;

import java.security.PublicKey;

/** Trang thai so cai cua mot the ma backend dang luu, dung de doi chieu bien nhan. */
public record CardLedgerState(PublicKey publicKey, boolean active, boolean blacklisted,
        long lastCounter, long lastTimestamp, long balance) {
}
