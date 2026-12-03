package vn.kma.ktx.card;

import java.util.List;
import java.util.Optional;

public interface CardRepository {
    /** studentId null thi lay moi the. */
    List<Card> list(Long studentId);

    Optional<Card> find(byte[] cardId);

    /** Khoa dong the den het giao dich de hai yeu cau dong thoi khong cung ghi so. */
    Optional<Card> findForUpdate(byte[] cardId);

    /** true neu sinh vien co the chua bi huy. */
    boolean hasLiveCard(long studentId);

    void insert(byte[] cardId, long studentId);

    void setPublicKey(byte[] cardId, byte[] modulus, byte[] exponent, byte[] certificate);

    void setState(byte[] cardId, int state);

    void updateLedger(byte[] cardId, long balance, long counter, long timestamp);

    void markNeedsReconciliation(byte[] cardId);
}
