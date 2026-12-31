package vn.kma.ktx.access;

import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.kma.ktx.web.Hex;
import vn.kma.ktx.web.PageResult;

@Repository
class JdbcAccessRepository implements AccessRepository {
    private final JdbcClient jdbc;

    JdbcAccessRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(byte[] cardId, Event event) {
        jdbc.sql("""
                        INSERT INTO access_log (card_id, sequence_no, direction, violation, card_timestamp, gate_id)
                        VALUES (?, ?, ?, ?, ?, ?)""")
                .params(cardId, event.sequence(), event.direction(), event.result() == 1, event.timestamp(),
                        event.gateId())
                .update();
    }

    @Override
    public List<Presence> latestPerCard() {
        return jdbc.sql("""
                        SELECT card_id, direction, card_timestamp FROM (
                            SELECT card_id, direction, card_timestamp,
                                   ROW_NUMBER() OVER (PARTITION BY card_id ORDER BY card_timestamp DESC, id DESC) AS rn
                            FROM access_log) latest
                        WHERE rn = 1""")
                .query((rows, rowNumber) -> new Presence(Hex.of(rows.getBytes("card_id")), rows.getInt("direction"),
                        rows.getLong("card_timestamp")))
                .list();
    }

    @Override
    public PageResult<Event> page(byte[] cardId, Long studentId, boolean violationOnly, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (cardId != null) {
            where.append(" AND card_id = ?");
            params.add(cardId);
        }
        if (studentId != null) {
            where.append(" AND card_id IN (SELECT card_id FROM card WHERE student_id = ?)");
            params.add(studentId);
        }
        if (violationOnly) {
            where.append(" AND violation = 1");
        }
        long total = jdbc.sql("SELECT COUNT(*) FROM access_log" + where).params(params).query(Long.class).single();
        params.add((long) page * size);
        params.add(size);
        List<Event> items = jdbc.sql("SELECT card_id, direction, violation, sequence_no, card_timestamp, gate_id"
                        + " FROM access_log" + where
                        + " ORDER BY card_timestamp DESC, id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
                .params(params)
                .query((rows, rowNumber) -> new Event(Hex.of(rows.getBytes("card_id")), rows.getInt("direction"),
                        rows.getBoolean("violation") ? 1 : 0, rows.getInt("sequence_no"),
                        rows.getLong("card_timestamp"), rows.getLong("gate_id")))
                .list();
        return new PageResult<>(items, total);
    }
}
