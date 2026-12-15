package vn.kma.ktx.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import vn.kma.ktx.audit.AuditTrail;

/** Ban gia trong bo nho cua cac kho du lieu, dung chung cho kiem thu dang nhap. */
public final class InMemoryAuthStores {

    public static final class Users implements UserRepository {
        private final Map<Long, UserAccount> byId = new LinkedHashMap<>();

        void clear() {
            byId.clear();
        }

        @Override
        public Optional<UserAccount> findByUsername(String username) {
            return byId.values().stream().filter(user -> user.username().equals(username)).findFirst();
        }

        @Override
        public Optional<UserAccount> findById(long id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public boolean existsWithRole(Role role) {
            return byId.values().stream().anyMatch(user -> user.role() == role);
        }

        @Override
        public long insert(String username, String passwordHash, Role role, Long studentId, boolean mustChange) {
            long id = byId.size() + 1L;
            byId.put(id, new UserAccount(id, username, passwordHash, role, studentId, mustChange, false));
            return id;
        }

        @Override
        public void updatePassword(long userId, String passwordHash, boolean mustChange) {
            UserAccount old = byId.get(userId);
            byId.put(userId, new UserAccount(userId, old.username(), passwordHash, old.role(), old.studentId(),
                    mustChange, old.disabled()));
        }

        @Override
        public List<UserSummary> list(Long studentId) {
            return byId.values().stream()
                    .filter(user -> studentId == null || studentId.equals(user.studentId()))
                    .map(user -> new UserSummary(user.id(), user.username(), user.role(), user.studentId(), null, null,
                            user.mustChangePassword(), user.disabled()))
                    .toList();
        }

        @Override
        public void updateRole(long userId, Role role) {
            UserAccount old = byId.get(userId);
            byId.put(userId, new UserAccount(userId, old.username(), old.passwordHash(), role, old.studentId(),
                    old.mustChangePassword(), old.disabled()));
        }

        @Override
        public void setDisabled(long userId, boolean disabled) {
            UserAccount old = byId.get(userId);
            byId.put(userId, new UserAccount(userId, old.username(), old.passwordHash(), old.role(), old.studentId(),
                    old.mustChangePassword(), disabled));
        }

        @Override
        public List<Long> lockActiveAdminIds() {
            return byId.values().stream().filter(user -> user.role() == Role.ADMIN && !user.disabled())
                    .map(UserAccount::id).toList();
        }

        void disable(long userId) {
            UserAccount old = byId.get(userId);
            byId.put(userId, new UserAccount(userId, old.username(), old.passwordHash(), old.role(), old.studentId(),
                    old.mustChangePassword(), true));
        }
    }

    public static final class RefreshTokens implements RefreshTokenRepository {
        private record Row(byte[] hash, RefreshTokenRecord value) {
        }

        private final List<Row> rows = new ArrayList<>();

        void clear() {
            rows.clear();
        }

        @Override
        public void save(long userId, byte[] tokenHash, Instant expiresAt) {
            rows.add(new Row(tokenHash, new RefreshTokenRecord(rows.size() + 1L, userId, expiresAt, null)));
        }

        @Override
        public Optional<RefreshTokenRecord> findByHash(byte[] tokenHash) {
            return rows.stream().filter(row -> Arrays.equals(row.hash(), tokenHash)).map(Row::value).findFirst();
        }

        @Override
        public boolean revoke(long id, Instant at) {
            Row row = rows.get((int) id - 1);
            if (row.value().revokedAt() != null) {
                return false;
            }
            RefreshTokenRecord old = row.value();
            rows.set((int) id - 1,
                    new Row(row.hash(), new RefreshTokenRecord(id, old.userId(), old.expiresAt(), at)));
            return true;
        }

        @Override
        public void revokeAllForUser(long userId, Instant at) {
            rows.stream().map(Row::value).filter(value -> value.userId() == userId).toList()
                    .forEach(value -> revoke(value.id(), at));
        }
    }

    public static final class Audit implements AuditTrail {
        final List<String> entries = new ArrayList<>();

        @Override
        public void record(String actor, String action, String objectType, String objectId, String description) {
            entries.add(actor + " " + action + " " + objectType + " " + objectId);
        }
    }

    static final class MutableClock extends Clock {
        private Instant now = Instant.now();

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private InMemoryAuthStores() {
    }
}
