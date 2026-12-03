package vn.kma.ktx.auth;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository {
    void save(long userId, byte[] tokenHash, Instant expiresAt);

    Optional<RefreshTokenRecord> findByHash(byte[] tokenHash);

    /** Thu hoi neu chua bi thu hoi; false nghia la yeu cau khac da dung token nay truoc. */
    boolean revoke(long id, Instant at);

    void revokeAllForUser(long userId, Instant at);
}
