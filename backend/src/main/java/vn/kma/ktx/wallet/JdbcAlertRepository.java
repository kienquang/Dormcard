package vn.kma.ktx.wallet;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAlertRepository implements AlertRepository {
    private final JdbcClient jdbc;

    JdbcAlertRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<OpenAlert> findOpen(long id) {
        return jdbc.sql("SELECT id, card_id FROM security_alert WITH (UPDLOCK) WHERE id = ? AND resolved_at IS NULL")
                .param(id)
                .query((rows, rowNumber) -> new OpenAlert(rows.getLong("id"), rows.getBytes("card_id")))
                .optional();
    }

    @Override
    public void resolve(long id, String resolution, String resolvedBy) {
        jdbc.sql("""
                        UPDATE security_alert SET resolved_at = SYSUTCDATETIME(), resolution = ?, resolved_by = ?
                        WHERE id = ?""")
                .params(resolution, resolvedBy, id).update();
    }

    @Override
    public int countOpenForCard(byte[] cardId) {
        return jdbc.sql("SELECT COUNT(*) FROM security_alert WHERE card_id = ? AND resolved_at IS NULL")
                .param(cardId).query(Integer.class).single();
    }

    @Override
    public void clearReconciliation(byte[] cardId) {
        jdbc.sql("UPDATE card SET needs_reconciliation = 0 WHERE card_id = ?").param(cardId).update();
    }
}
