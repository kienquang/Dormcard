package vn.kma.ktx.wallet;

import java.time.Instant;
import java.util.List;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.web.PageResult;

public interface LedgerRepository {
    record Transaction(long id, String cardId, long counter, int type, long amount, int serviceCode,
            long balanceAfter, long timestamp, long terminalId) {
    }

    record Alert(long id, String cardId, String kind, String detail, Instant createdAt) {
    }

    /** Luu giao dich da xac minh, tra ve id. */
    long insert(Receipt receipt, long createdBy);

    /** cardId, studentId null thi khong loc. */
    PageResult<Transaction> page(byte[] cardId, Long studentId, int page, int size);

    /** Giao dich co thoi diem tren the trong [from, to) (epoch giay), xep theo thoi gian. */
    List<Transaction> between(long from, long to);

    void addAlert(byte[] cardId, String kind, String detail);

    /** Canh bao chua xu ly. */
    List<Alert> openAlerts();
}
