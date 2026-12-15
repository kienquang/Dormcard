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
class JdbcTopupOrderRepository implements TopupOrderRepository {
    private static final String SELECT = """
            SELECT o.id, o.student_id, s.student_code, s.full_name, o.amount, o.status, o.applied_card, o.created_at,
                o.source_card
            FROM topup_order o JOIN student s ON s.id = o.student_id
            """;

    private final JdbcClient jdbc;

    JdbcTopupOrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long insert(long studentId, long amount) {
        return jdbc.sql("INSERT INTO topup_order (student_id, amount, status) OUTPUT INSERTED.id VALUES (?, ?, ?)")
                .params(studentId, amount, TopupOrder.WAITING_PAYMENT).query(Long.class).single();
    }

    @Override
    public long insertTransfer(long studentId, long amount, String sourceCard, String actor) {
        return jdbc.sql("""
                        INSERT INTO topup_order (student_id, amount, status, source_card, handled_by)
                        OUTPUT INSERTED.id VALUES (?, ?, ?, ?, ?)""")
                .params(studentId, amount, TopupOrder.PAID, sourceCard, actor).query(Long.class).single();
    }

    @Override
    public void recordCounter(long id, long counter) {
        jdbc.sql("UPDATE topup_order SET applied_counter = ? WHERE id = ?").params(counter, id).update();
    }

    @Override
    public List<TopupOrder> list(Long studentId) {
        var statement = studentId == null
                ? jdbc.sql(SELECT + " ORDER BY o.id DESC")
                : jdbc.sql(SELECT + " WHERE o.student_id = ? ORDER BY o.id DESC").param(studentId);
        return statement.query((rows, rowNumber) -> map(rows)).list();
    }

    @Override
    public Optional<TopupOrder> find(long id) {
        return jdbc.sql(SELECT + " WHERE o.id = ?").param(id).query((rows, rowNumber) -> map(rows)).optional();
    }

    @Override
    public boolean transition(long id, String from, String to, String actor, String appliedCard) {
        return jdbc.sql("""
                        UPDATE topup_order SET status = ?, handled_by = ?, applied_card = ?,
                            updated_at = SYSUTCDATETIME()
                        WHERE id = ? AND status = ?""")
                .params(to, actor, appliedCard, id, from).update() == 1;
    }

    private static TopupOrder map(ResultSet rows) throws SQLException {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone(ZoneOffset.UTC));
        return new TopupOrder(rows.getLong("id"), rows.getLong("student_id"), rows.getString("student_code"),
                rows.getString("full_name"), rows.getLong("amount"), rows.getString("status"),
                rows.getString("applied_card"), rows.getTimestamp("created_at", utc).toInstant(),
                rows.getString("source_card"));
    }
}
