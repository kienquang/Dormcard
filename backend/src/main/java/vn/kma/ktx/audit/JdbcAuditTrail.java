package vn.kma.ktx.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.web.PageResult;

@Repository
class JdbcAuditTrail implements AuditTrail, AuditReader {
    /** Do dai cot description. */
    private static final int MAX_DESCRIPTION = 200;
    private static final String SELECT = """
            SELECT id, occurred_at, actor, action, object_type, object_id, description, prev_hash, hash FROM audit_log
            """;

    private final JdbcClient jdbc;
    private final Clock clock;

    JdbcAuditTrail(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** UPDLOCK, HOLDLOCK: hai yeu cau dong thoi khong cung noi vao mot bam truoc lam re nhanh chuoi. */
    @Override
    @Transactional
    public void record(String actor, String action, String objectType, String objectId, String description) {
        byte[] previous = jdbc.sql("SELECT TOP 1 hash FROM audit_log WITH (UPDLOCK, HOLDLOCK) ORDER BY id DESC")
                .query((rows, rowNumber) -> rows.getBytes(1)).optional().orElse(new byte[AuditHash.LENGTH]);
        // Cot DATETIME2(3) giu toi mili giay: bam dung gia tri se doc lai duoc.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        // Cat truoc khi bam de gia tri duoc bam dung voi gia tri duoc luu.
        String text = description.length() > MAX_DESCRIPTION ? description.substring(0, MAX_DESCRIPTION) : description;
        AuditHash.Entry entry = new AuditHash.Entry(now, actor, action, objectType, objectId, text);
        jdbc.sql("""
                        INSERT INTO audit_log
                            (occurred_at, actor, action, object_type, object_id, description, prev_hash, hash)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(LocalDateTime.ofInstant(now, ZoneOffset.UTC), actor, action, objectType, objectId,
                        text, previous, AuditHash.of(previous, entry))
                .update();
    }

    @Override
    public PageResult<Row> page(int page, int size) {
        long total = jdbc.sql("SELECT COUNT(*) FROM audit_log").query(Long.class).single();
        List<Row> items = jdbc.sql(SELECT + " ORDER BY id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
                .params((long) page * size, size).query(JdbcAuditTrail::map).list();
        return new PageResult<>(items, total);
    }

    @Override
    public List<Row> after(long afterId, int limit) {
        return jdbc.sql(SELECT + " WHERE id > ? ORDER BY id OFFSET 0 ROWS FETCH NEXT ? ROWS ONLY")
                .params(afterId, limit).query(JdbcAuditTrail::map).list();
    }

    private static Row map(ResultSet rows, int rowNumber) throws SQLException {
        return new Row(rows.getLong("id"),
                rows.getObject("occurred_at", LocalDateTime.class).toInstant(ZoneOffset.UTC), rows.getString("actor"),
                rows.getString("action"), rows.getString("object_type"), rows.getString("object_id"),
                rows.getString("description"), rows.getBytes("prev_hash"), rows.getBytes("hash"));
    }
}
