package vn.kma.ktx.residency;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface ResidencyRepository {
    enum Type {
        CHECK_IN, RENEW, TRANSFER, CHECK_OUT
    }

    /** fromRoom, toRoom dang "A1-101"; null neu khong co. */
    record Event(long id, Type type, String fromRoom, String toRoom, LocalDate oldEnd, LocalDate newEnd, String note,
            String createdBy, Instant createdAt) {
    }

    record NewEvent(long studentId, Type type, Long fromRoomId, Long toRoomId, LocalDate oldEnd, LocalDate newEnd,
            String note, String createdBy) {
    }

    /** Moi nhat truoc. */
    List<Event> history(long studentId);

    void add(NewEvent event);
}
