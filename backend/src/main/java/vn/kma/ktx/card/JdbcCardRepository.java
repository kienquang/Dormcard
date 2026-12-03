package vn.kma.ktx.card;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.kma.ktx.web.Hex;

@Repository
class JdbcCardRepository implements CardRepository {
    private static final String COLUMNS = """
            SELECT c.card_id, c.student_id, s.student_code, s.full_name, c.state, c.balance, c.last_counter,
                   c.last_txn_timestamp, c.access_expires_at, c.curfew_start, c.curfew_end, c.needs_reconciliation,
                   c.modulus, c.exponent, s.contract_end,
                   CASE WHEN EXISTS (SELECT 1 FROM blacklist b WHERE b.card_id = c.card_id AND b.removed_at IS NULL)
                        THEN 1 ELSE 0 END AS blacklisted
            """;
    private static final String FROM = " FROM card c JOIN student s ON s.id = c.student_id";

    private final JdbcClient jdbc;

    JdbcCardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Card> list(Long studentId) {
        var statement = studentId == null
                ? jdbc.sql(COLUMNS + FROM + " ORDER BY c.issued_at DESC")
                : jdbc.sql(COLUMNS + FROM + " WHERE c.student_id = ? ORDER BY c.issued_at DESC").param(studentId);
        return statement.query(JdbcCardRepository::map).list();
    }

    @Override
    public Optional<Card> find(byte[] cardId) {
        return jdbc.sql(COLUMNS + FROM + " WHERE c.card_id = ?").param(cardId).query(JdbcCardRepository::map)
                .optional();
    }

    @Override
    public Optional<Card> findForUpdate(byte[] cardId) {
        return jdbc.sql(COLUMNS + " FROM card c WITH (UPDLOCK, HOLDLOCK) JOIN student s ON s.id = c.student_id"
                        + " WHERE c.card_id = ?")
                .param(cardId).query(JdbcCardRepository::map).optional();
    }

    @Override
    public boolean hasLiveCard(long studentId) {
        return jdbc.sql("SELECT COUNT(*) FROM card WHERE student_id = ? AND state <> 3").param(studentId)
                .query(Integer.class).single() > 0;
    }

    @Override
    public void insert(byte[] cardId, long studentId) {
        jdbc.sql("INSERT INTO card (card_id, student_id, state) VALUES (?, ?, 0)").params(cardId, studentId).update();
    }

    @Override
    public void setPublicKey(byte[] cardId, byte[] modulus, byte[] exponent, byte[] certificate) {
        jdbc.sql("UPDATE card SET modulus = ?, exponent = ?, certificate = ? WHERE card_id = ?")
                .params(modulus, exponent, certificate, cardId).update();
    }

    @Override
    public void setState(byte[] cardId, int state) {
        jdbc.sql("UPDATE card SET state = ? WHERE card_id = ?").params(state, cardId).update();
    }

    @Override
    public void updateLedger(byte[] cardId, long balance, long counter, long timestamp) {
        jdbc.sql("UPDATE card SET balance = ?, last_counter = ?, last_txn_timestamp = ? WHERE card_id = ?")
                .params(balance, counter, timestamp, cardId).update();
    }

    @Override
    public void markNeedsReconciliation(byte[] cardId) {
        jdbc.sql("UPDATE card SET needs_reconciliation = 1 WHERE card_id = ?").param(cardId).update();
    }

    private static Card map(ResultSet rows, int rowNumber) throws SQLException {
        long expires = rows.getLong("access_expires_at");
        Long accessExpiresAt = rows.wasNull() ? null : expires;
        int start = rows.getInt("curfew_start");
        Integer curfewStart = rows.wasNull() ? null : start;
        int end = rows.getInt("curfew_end");
        Integer curfewEnd = rows.wasNull() ? null : end;
        Date contractEnd = rows.getDate("contract_end");
        return new Card(Hex.of(rows.getBytes("card_id")), rows.getLong("student_id"), rows.getString("student_code"),
                rows.getString("full_name"), rows.getInt("state"), rows.getLong("balance"),
                rows.getLong("last_counter"), rows.getLong("last_txn_timestamp"), accessExpiresAt, curfewStart,
                curfewEnd, rows.getBoolean("blacklisted"), rows.getBoolean("needs_reconciliation"),
                rows.getBytes("modulus"), rows.getBytes("exponent"), contractEnd.toLocalDate());
    }
}
