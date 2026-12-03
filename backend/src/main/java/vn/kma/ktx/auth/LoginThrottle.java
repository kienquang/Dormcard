package vn.kma.ktx.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Khoa tam mot ten dang nhap sau nhieu lan sai lien tiep. Luu trong bo nho cua mot tien trinh. */
@Component
public class LoginThrottle {
    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    /** Chan viec nhoi ten ngau nhien lam day bo nho. */
    private static final int MAX_TRACKED_NAMES = 10_000;

    private record Attempts(int failures, Instant last) {
    }

    private final Map<String, Attempts> attemptsByName = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    public boolean isLocked(String username) {
        Attempts attempts = attemptsByName.get(username);
        if (attempts == null) {
            return false;
        }
        if (isExpired(attempts)) {
            attemptsByName.remove(username);
            return false;
        }
        return attempts.failures() >= MAX_FAILURES;
    }

    public void recordFailure(String username) {
        if (attemptsByName.size() >= MAX_TRACKED_NAMES) {
            attemptsByName.values().removeIf(this::isExpired);
        }
        attemptsByName.merge(username, new Attempts(1, clock.instant()),
                (old, added) -> new Attempts(isExpired(old) ? 1 : old.failures() + 1, added.last()));
    }

    public void recordSuccess(String username) {
        attemptsByName.remove(username);
    }

    private boolean isExpired(Attempts attempts) {
        return clock.instant().isAfter(attempts.last().plus(LOCK_DURATION));
    }
}
