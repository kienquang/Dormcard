package vn.kma.ktx.wallet;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.web.Hex;
import vn.kma.ktx.web.PageResult;

@Repository
class JdbcLedgerRepository implements LedgerRepository {
    private static final String SELECT = """
            SELECT t.id, t.card_id, t.counter, t.type, t.amount, t.service_code, t.balance_after, t.card_timestamp,
                   t.terminal_id
            FROM wallet_transaction t
            """;

    private final JdbcClient jdbc;

    JdbcLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long insert(Receipt receipt, long createdBy) {
        return jdbc.sql("""
                        INSERT INTO wallet_transaction (card_id, counter, type, amount, service_code, card_timestamp,
                            terminal_id, balance_after, signature, created_by)
                        OUTPUT INSERTED.id VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(receipt.cardId(), receipt.counter(), receipt.type().code(), receipt.amount(),
                        receipt.serviceCode(), receipt.timestamp(), receipt.terminalId(), receipt.balanceAfter(),
                        receipt.signature(), createdBy)
                .query(Long.class).single();
    }

    @Override
    public PageResult<Transaction> page(byte[] cardId, Long studentId, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (cardId != null) {
            where.append(" AND t.card_id = ?");
            params.add(cardId);
        }
        if (studentId != null) {
            where.append(" AND t.card_id IN (SELECT card_id FROM card WHERE student_id = ?)");
            params.add(studentId);
        }
        long total = jdbc.sql("SELECT COUNT(*) FROM wallet_transaction t" + where).params(params)
                .query(Long.class).single();
        params.add((long) page * size);
        params.add(size);
        List<Transaction> items = jdbc.sql(SELECT + where + " ORDER BY t.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
                .params(params).query(JdbcLedgerRepository::map).list();
        return new PageResult<>(items, total);
    }

    @Override
    public List<Transaction> between(long from, long to) {
        return jdbc.sql(SELECT + " WHERE t.card_timestamp >= ? AND t.card_timestamp < ? ORDER BY t.card_timestamp, t.id")
                .params(from, to).query(JdbcLedgerRepository::map).list();
    }

    @Override
    public void addAlert(byte[] cardId, String kind, String detail) {
        jdbc.sql("INSERT INTO security_alert (card_id, kind, detail) VALUES (?, ?, ?)")
                .params(cardId, kind, detail).update();
    }

    @Override
    public List<Alert> openAlerts() {
        return jdbc.sql("""
                        SELECT id, card_id, kind, detail, created_at FROM security_alert
                        WHERE resolved_at IS NULL ORDER BY id DESC""")
                .query((rows, rowNumber) -> new Alert(rows.getLong("id"), Hex.of(rows.getBytes("card_id")),
                        rows.getString("kind"), rows.getString("detail"),
                        rows.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)))
                .list();
    }

    private static Transaction map(ResultSet rows, int rowNumber) throws SQLException {
        return new Transaction(rows.getLong("id"), Hex.of(rows.getBytes("card_id")), rows.getLong("counter"),
                rows.getInt("type"), rows.getLong("amount"), rows.getInt("service_code"),
                rows.getLong("balance_after"), rows.getLong("card_timestamp"), rows.getLong("terminal_id"));
    }
}
