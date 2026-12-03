package vn.kma.ktx.card;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.kma.ktx.web.Hex;

@Repository
class JdbcBlacklistRepository implements BlacklistRepository {
    private final JdbcClient jdbc;

    JdbcBlacklistRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Entry> active() {
        return jdbc.sql("SELECT card_id, reason, added_at FROM blacklist WHERE removed_at IS NULL ORDER BY added_at DESC")
                .query((rows, rowNumber) -> new Entry(Hex.of(rows.getBytes("card_id")), rows.getString("reason"),
                        rows.getObject("added_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)))
                .list();
    }

    @Override
    public boolean isListed(byte[] cardId) {
        return jdbc.sql("SELECT COUNT(*) FROM blacklist WHERE card_id = ? AND removed_at IS NULL").param(cardId)
                .query(Integer.class).single() > 0;
    }

    @Override
    public void add(byte[] cardId, String reason, long userId) {
        jdbc.sql("INSERT INTO blacklist (card_id, reason, added_by) VALUES (?, ?, ?)")
                .params(cardId, reason, userId).update();
    }

    @Override
    public boolean remove(byte[] cardId) {
        return jdbc.sql("UPDATE blacklist SET removed_at = SYSUTCDATETIME() WHERE card_id = ? AND removed_at IS NULL")
                .param(cardId).update() > 0;
    }
}
