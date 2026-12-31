package vn.kma.ktx.access;

import java.util.List;
import vn.kma.ktx.web.PageResult;

public interface AccessRepository {
    /** result 1 = trong gio gioi nghiem. */
    record Event(String cardId, int direction, int result, int sequence, long timestamp, long gateId) {
    }

    /** Luot quet moi nhat cua mot the: direction 1 = vao, 2 = ra; timestamp la gio the ghi. */
    record Presence(String cardId, int direction, long timestamp) {
    }

    void insert(byte[] cardId, Event event);

    /** Luot vao ra moi nhat cua tung the da tung qua cong. */
    List<Presence> latestPerCard();

    /** cardId, studentId null thi khong loc. */
    PageResult<Event> page(byte[] cardId, Long studentId, boolean violationOnly, int page, int size);
}
