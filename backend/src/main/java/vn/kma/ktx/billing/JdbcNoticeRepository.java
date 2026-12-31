package vn.kma.ktx.billing;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** sent_at luu theo UTC. */
@Repository
class JdbcNoticeRepository implements NoticeRepository {
    private static final String SELECT = "SELECT student_id, period, sent_at FROM payment_notice";

    private final JdbcClient jdbc;

    JdbcNoticeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Notice> byPeriod(String period) {
        return jdbc.sql(SELECT + " WHERE period = ?").param(period).query(JdbcNoticeRepository::notice).list();
    }

    @Override
    public List<Notice> byStudent(long studentId) {
        return jdbc.sql(SELECT + " WHERE student_id = ? ORDER BY period DESC").param(studentId)
                .query(JdbcNoticeRepository::notice).list();
    }

    @Override
    public void save(long studentId, String period, long userId, Instant sentAt) {
        Timestamp at = Timestamp.valueOf(LocalDateTime.ofInstant(sentAt, ZoneOffset.UTC));
        int updated = jdbc.sql("UPDATE payment_notice SET sent_at = ?, sent_by = ? WHERE student_id = ? AND period = ?")
                .params(at, userId, studentId, period).update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO payment_notice (student_id, period, sent_at, sent_by) VALUES (?, ?, ?, ?)")
                    .params(studentId, period, at, userId).update();
        }
    }

    private static Notice notice(ResultSet rows, int rowNumber) throws SQLException {
        return new Notice(rows.getLong("student_id"), rows.getString("period"),
                rows.getTimestamp("sent_at").toLocalDateTime().toInstant(ZoneOffset.UTC));
    }
}
