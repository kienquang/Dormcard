package vn.kma.ktx.access;

import vn.kma.ktx.web.PageResult;

public interface AccessRepository {
    /** result 1 = trong gio gioi nghiem. */
    record Event(String cardId, int direction, int result, int sequence, long timestamp, long gateId) {
    }

    void insert(byte[] cardId, Event event);

    /** cardId, studentId null thi khong loc. */
    PageResult<Event> page(byte[] cardId, Long studentId, boolean violationOnly, int page, int size);
}
