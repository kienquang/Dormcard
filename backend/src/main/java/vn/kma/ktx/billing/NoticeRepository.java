package vn.kma.ktx.billing;

import java.time.Instant;
import java.util.List;

public interface NoticeRepository {
    record Notice(long studentId, String period, Instant sentAt) {
    }

    List<Notice> byPeriod(String period);

    /** Moi nhat truoc. */
    List<Notice> byStudent(long studentId);

    /** Gui lai thi chi cap nhat thoi diem va nguoi gui. */
    void save(long studentId, String period, long userId, Instant sentAt);
}
