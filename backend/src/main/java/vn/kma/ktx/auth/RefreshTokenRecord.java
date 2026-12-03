package vn.kma.ktx.auth;

import java.time.Instant;

/** Mot token lam moi da luu (chi luu bam); revokedAt khac null la da dung hoac bi thu hoi. */
public record RefreshTokenRecord(long id, long userId, Instant expiresAt, Instant revokedAt) {
}
