package vn.kma.ktx.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.spec.SecretKeySpec;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import vn.kma.ktx.security.SecurityProperties;
import vn.kma.ktx.web.ApiException;

class AuthServiceTest {
    private static final String PASSWORD = "mat-khau-tam-1";
    private static final String NEW_PASSWORD = "mat-khau-moi-22";
    private static final int FAST_BCRYPT_STRENGTH = 4;

    private final InMemoryAuthStores.Users users = new InMemoryAuthStores.Users();
    private final InMemoryAuthStores.RefreshTokens refreshTokens = new InMemoryAuthStores.RefreshTokens();
    private final InMemoryAuthStores.Audit audit = new InMemoryAuthStores.Audit();
    private final InMemoryAuthStores.MutableClock clock = new InMemoryAuthStores.MutableClock();
    private final PasswordEncoder passwords = new BCryptPasswordEncoder(FAST_BCRYPT_STRENGTH);
    private AuthService auth;
    private long userId;

    @BeforeEach
    void setUp() {
        String secret = "khoa-kiem-thu-du-dai-hon-ba-muoi-hai-byte";
        SecurityProperties properties =
                new SecurityProperties(secret, Duration.ofMinutes(15), Duration.ofDays(7), null);
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(
                new ImmutableSecret<>(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        auth = new AuthService(users, refreshTokens, passwords, new TokenService(encoder, properties, clock),
                new LoginThrottle(clock), audit, clock);
        userId = users.insert("admin", passwords.encode(PASSWORD), Role.ADMIN, null, true);
    }

    @Test
    void should_log_in_with_username_in_any_case() {
        Session session = auth.login("  ADMIN ", PASSWORD);

        assertThat(session.user().id()).isEqualTo(userId);
        assertThat(session.accessToken()).isNotBlank();
        assertThat(session.expiresIn()).isEqualTo(900);
    }

    @Test
    void should_reject_wrong_password() {
        assertCode(() -> auth.login("admin", "sai-mat-khau"), "INVALID_CREDENTIALS");
    }

    @Test
    void should_give_the_same_error_for_unknown_user() {
        assertCode(() -> auth.login("khong-co", PASSWORD), "INVALID_CREDENTIALS");
    }

    @Test
    void should_reject_disabled_user() {
        users.disable(userId);

        assertCode(() -> auth.login("admin", PASSWORD), "INVALID_CREDENTIALS");
    }

    @Test
    void should_lock_after_five_failures_even_with_the_right_password() {
        failFiveTimes();

        assertCode(() -> auth.login("admin", PASSWORD), "TOO_MANY_ATTEMPTS");
    }

    @Test
    void should_unlock_after_the_lock_duration() {
        failFiveTimes();

        clock.advance(LoginThrottle.LOCK_DURATION.plusSeconds(1));

        assertThat(auth.login("admin", PASSWORD).user().id()).isEqualTo(userId);
    }

    @Test
    void should_rotate_the_refresh_token() {
        String first = auth.login("admin", PASSWORD).refreshToken();

        String second = auth.refresh(first).refreshToken();

        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void should_revoke_every_session_when_a_used_refresh_token_is_replayed() {
        String first = auth.login("admin", PASSWORD).refreshToken();
        String second = auth.refresh(first).refreshToken();

        assertCode(() -> auth.refresh(first), "INVALID_REFRESH_TOKEN");

        assertCode(() -> auth.refresh(second), "INVALID_REFRESH_TOKEN");
    }

    @Test
    void should_reject_expired_refresh_token() {
        String token = auth.login("admin", PASSWORD).refreshToken();

        clock.advance(Duration.ofDays(8));

        assertCode(() -> auth.refresh(token), "INVALID_REFRESH_TOKEN");
    }

    @Test
    void should_reject_refresh_after_logout() {
        String token = auth.login("admin", PASSWORD).refreshToken();

        auth.logout("admin", token);

        assertCode(() -> auth.refresh(token), "INVALID_REFRESH_TOKEN");
    }

    @Test
    void should_change_password_end_sessions_and_write_audit() {
        String token = auth.login("admin", PASSWORD).refreshToken();

        auth.changePassword("admin", PASSWORD, NEW_PASSWORD);

        assertThat(auth.login("admin", NEW_PASSWORD).user().mustChangePassword()).isFalse();
        assertCode(() -> auth.refresh(token), "INVALID_REFRESH_TOKEN");
        assertThat(audit.entries).containsExactly("admin CHANGE_PASSWORD USER " + userId);
    }

    @Test
    void should_not_change_password_when_old_password_is_wrong() {
        assertCode(() -> auth.changePassword("admin", "sai-mat-khau", NEW_PASSWORD), "WRONG_OLD_PASSWORD");

        assertThat(audit.entries).isEmpty();
    }

    @Test
    void should_reject_new_password_shorter_than_ten_characters() {
        assertCode(() -> auth.changePassword("admin", PASSWORD, "ngan-qua1"), "WEAK_PASSWORD");
    }

    @Test
    void should_reject_new_password_longer_than_72_bytes() {
        assertCode(() -> auth.changePassword("admin", PASSWORD, "ă".repeat(37)), "WEAK_PASSWORD");
    }

    @Test
    void should_reject_reusing_the_old_password() {
        assertCode(() -> auth.changePassword("admin", PASSWORD, PASSWORD), "WEAK_PASSWORD");
    }

    private void failFiveTimes() {
        for (int attempt = 0; attempt < LoginThrottle.MAX_FAILURES; attempt++) {
            assertCode(() -> auth.login("admin", "sai-mat-khau"), "INVALID_CREDENTIALS");
        }
    }

    private static void assertCode(ThrowingCallable action, String code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.code()).isEqualTo(code));
    }
}
