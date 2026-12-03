package vn.kma.ktx.card;

import java.time.Instant;
import java.util.List;

public interface BlacklistRepository {
    record Entry(String cardId, String reason, Instant addedAt) {
    }

    /** Cac the dang bi chan. */
    List<Entry> active();

    boolean isListed(byte[] cardId);

    void add(byte[] cardId, String reason, long userId);

    /** false neu the khong nam trong danh sach. */
    boolean remove(byte[] cardId);
}
