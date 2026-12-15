package vn.kma.ktx.wallet;

import java.util.Optional;

public interface AlertRepository {
    /** cardId co the null voi canh bao khong gan the. */
    record OpenAlert(long id, byte[] cardId) {
    }

    /** Canh bao chua xu ly, khoa dong den het giao dich. */
    Optional<OpenAlert> findOpen(long id);

    void resolve(long id, String resolution, String resolvedBy);

    int countOpenForCard(byte[] cardId);

    void clearReconciliation(byte[] cardId);
}
