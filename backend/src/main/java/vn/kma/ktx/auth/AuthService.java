package vn.kma.ktx.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

@Service
public class AuthService {
    private static final Logger LOG = LoggerFactory.getLogger(AuthService.class);
    private static final int MIN_PASSWORD_LENGTH = 10;
    /** BCrypt chi xet 72 byte dau. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final LoginThrottle throttle;
    private final AuditTrail audit;
    private final Clock clock;
    /** Bam gia de thoi gian phan hoi khong tiet lo ten dang nhap co ton tai hay khong. */
    private final String decoyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder passwords,
            TokenService tokens, LoginThrottle throttle, AuditTrail audit, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwords = passwords;
        this.tokens = tokens;
        this.throttle = throttle;
        this.audit = audit;
        this.clock = clock;
        this.decoyHash = passwords.encode("khong-phai-mat-khau-that");
    }

    public Session login(String username, String password) {
        String name = normalize(username);
        if (throttle.isLocked(name)) {
            LOG.warn("Dang nhap bi khoa tam, username={}", name);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Sai quá nhiều lần, hãy thử lại sau");
        }
        UserAccount user = users.findByUsername(name).orElse(null);
        boolean matches = passwords.matches(password, user == null ? decoyHash : user.passwordHash());
        if (user == null || !matches || user.disabled()) {
            throttle.recordFailure(name);
            LOG.warn("Dang nhap that bai, username={}", name);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                    "Sai tên đăng nhập hoặc mật khẩu");
        }
        throttle.recordSuccess(name);
        LOG.info("Dang nhap thanh cong, userId={}, role={}", user.id(), user.role());
        return openSession(user);
    }

    /** Token lam moi chi dung mot lan. Dung lai token da thu hoi bi coi la lo token: thu hoi moi phien. */
    public Session refresh(String refreshToken) {
        Instant now = clock.instant();
        RefreshTokenRecord stored = refreshTokens.findByHash(TokenService.hash(refreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        if (stored.revokedAt() != null || !refreshTokens.revoke(stored.id(), now)) {
            LOG.warn("Token lam moi bi dung lai, userId={}; thu hoi moi phien", stored.userId());
            refreshTokens.revokeAllForUser(stored.userId(), now);
            throw invalidRefreshToken();
        }
        if (!now.isBefore(stored.expiresAt())) {
            throw invalidRefreshToken();
        }
        UserAccount user = users.findById(stored.userId()).filter(account -> !account.disabled())
                .orElseThrow(AuthService::invalidRefreshToken);
        return openSession(user);
    }

    public void logout(String username, String refreshToken) {
        UserAccount user = requireUser(username);
        refreshTokens.findByHash(TokenService.hash(refreshToken))
                .filter(stored -> stored.userId() == user.id())
                .ifPresent(stored -> refreshTokens.revoke(stored.id(), clock.instant()));
        LOG.debug("Dang xuat, userId={}", user.id());
    }

    @Transactional
    public void changePassword(String username, String oldPassword, String newPassword) {
        UserAccount user = requireUser(username);
        if (!passwords.matches(oldPassword, user.passwordHash())) {
            LOG.warn("Doi mat khau voi mat khau cu sai, userId={}", user.id());
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_OLD_PASSWORD", "Mật khẩu cũ không đúng");
        }
        requireStrong(newPassword, oldPassword);
        users.updatePassword(user.id(), passwords.encode(newPassword), false);
        refreshTokens.revokeAllForUser(user.id(), clock.instant());
        audit.record(user.username(), "CHANGE_PASSWORD", "USER", String.valueOf(user.id()), "Đổi mật khẩu");
        LOG.info("Doi mat khau thanh cong, userId={}", user.id());
    }

    public UserAccount requireUser(String username) {
        return users.findByUsername(username).filter(account -> !account.disabled())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                        "Phiên không còn hiệu lực"));
    }

    public static String normalize(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private Session openSession(UserAccount user) {
        String refreshToken = tokens.newRefreshToken();
        refreshTokens.save(user.id(), TokenService.hash(refreshToken), tokens.refreshTokenExpiry());
        return new Session(tokens.accessToken(user), refreshToken, tokens.accessTokenSeconds(), user);
    }

    private static void requireStrong(String newPassword, String oldPassword) {
        boolean tooShort = newPassword.length() < MIN_PASSWORD_LENGTH;
        boolean tooLong = newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
        if (tooShort || tooLong || newPassword.equals(oldPassword)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD",
                    "Mật khẩu mới phải dài 10 đến 72 byte và khác mật khẩu cũ");
        }
    }

    private static ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Phiên đã hết hạn");
    }
}
