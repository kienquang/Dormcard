package vn.kma.ktx.card;

import java.util.Optional;

/** Kho the: chip da ghi xong nhung chua gan cho sinh vien. */
public interface CardStockRepository {

    record Stock(byte[] cardId, byte[] modulus, byte[] exponent, byte[] certificate) {
    }

    boolean exists(byte[] cardId);

    void insert(Stock stock);

    /** Lay ra the ghi som nhat va xoa khoi kho; phai chay trong giao dich cua nguoi goi. */
    Optional<Stock> takeOldest();

    int count();
}
