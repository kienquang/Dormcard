package vn.kma.ktx.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Cac cot DATETIME2 luu gio UTC. */
@Repository
class JdbcRefreshTokenRepository implements RefreshTokenRepository {
    private final JdbcClient jdbc;

    JdbcRefreshTokenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(long userId, byte[] tokenHash, Instant expiresAt) {
        jdbc.sql("INSERT INTO refresh_token (user_id, token_hash, expires_at) VALUES (?, ?, ?)")
                .params(userId, tokenHash, toUtc(expiresAt)).update();
    }

    @Override
    public Optional<RefreshTokenRecord> findByHash(byte[] tokenHash) {
        return jdbc.sql("SELECT id, user_id, expires_at, revoked_at FROM refresh_token WHERE token_hash = ?")
                .param(tokenHash).query(JdbcRefreshTokenRepository::map).optional();
    }

    @Override
    public boolean revoke(long id, Instant at) {
        return jdbc.sql("UPDATE refresh_token SET revoked_at = ? WHERE id = ? AND revoked_at IS NULL")
                .params(toUtc(at), id).update() == 1;
    }

    @Override
    public void revokeAllForUser(long userId, Instant at) {
        jdbc.sql("UPDATE refresh_token SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL")
                .params(toUtc(at), userId).update();
    }

    private static LocalDateTime toUtc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static RefreshTokenRecord map(ResultSet rows, int rowNumber) throws SQLException {
        LocalDateTime revoked = rows.getObject("revoked_at", LocalDateTime.class);
        return new RefreshTokenRecord(rows.getLong("id"), rows.getLong("user_id"),
                rows.getObject("expires_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                revoked == null ? null : revoked.toInstant(ZoneOffset.UTC));
    }
}
