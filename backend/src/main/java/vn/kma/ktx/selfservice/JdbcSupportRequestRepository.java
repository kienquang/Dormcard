package vn.kma.ktx.selfservice;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSupportRequestRepository implements SupportRequestRepository {
    private static final String SELECT = """
            SELECT r.id, r.student_id, s.student_code, s.full_name, r.type, r.note, r.status, r.response, r.created_at
            FROM support_request r JOIN student s ON s.id = r.student_id
            """;

    private final JdbcClient jdbc;

    JdbcSupportRequestRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long insert(long studentId, String type, String note) {
        return jdbc.sql("""
                        INSERT INTO support_request (student_id, type, note, status)
                        OUTPUT INSERTED.id VALUES (?, ?, ?, ?)""")
                .params(studentId, type, note, SupportRequest.PENDING).query(Long.class).single();
    }

    @Override
    public List<SupportRequest> list(Long studentId) {
        var statement = studentId == null
                ? jdbc.sql(SELECT + " ORDER BY r.id DESC")
                : jdbc.sql(SELECT + " WHERE r.student_id = ? ORDER BY r.id DESC").param(studentId);
        return statement.query((rows, rowNumber) -> map(rows)).list();
    }

    @Override
    public Optional<SupportRequest> find(long id) {
        return jdbc.sql(SELECT + " WHERE r.id = ?").param(id).query((rows, rowNumber) -> map(rows)).optional();
    }

    @Override
    public boolean transition(long id, String from, String to, String response, String actor) {
        return jdbc.sql("""
                        UPDATE support_request SET status = ?, response = COALESCE(?, response), handled_by = ?,
                            updated_at = SYSUTCDATETIME()
                        WHERE id = ? AND status = ?""")
                .params(to, response, actor, id, from).update() == 1;
    }

    private static SupportRequest map(ResultSet rows) throws SQLException {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone(ZoneOffset.UTC));
        return new SupportRequest(rows.getLong("id"), rows.getLong("student_id"), rows.getString("student_code"),
                rows.getString("full_name"), rows.getString("type"), rows.getString("note"), rows.getString("status"),
                rows.getString("response"), rows.getTimestamp("created_at", utc).toInstant());
    }
}
