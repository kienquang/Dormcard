package vn.kma.ktx.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.kma.ktx.student.InMemoryStudents;
import vn.kma.ktx.student.StudentInput;
import vn.kma.ktx.web.ApiException;

class UserAdminServiceTest {
    private final InMemoryAuthStores.Users users = new InMemoryAuthStores.Users();
    private final InMemoryAuthStores.RefreshTokens tokens = new InMemoryAuthStores.RefreshTokens();
    private final InMemoryAuthStores.Audit audit = new InMemoryAuthStores.Audit();
    private final InMemoryStudents students = new InMemoryStudents();
    private final InMemoryAuthStores.MutableClock clock = new InMemoryAuthStores.MutableClock();
    private final PasswordEncoder passwords = new BCryptPasswordEncoder(4);
    private final UserAdminService service = new UserAdminService(users, tokens, students, passwords,
            new LoginThrottle(clock), audit, clock);

    private long adminId;
    private long studentId;

    @BeforeEach
    void setUp() {
        adminId = users.insert("admin", "x", Role.ADMIN, null, false);
        studentId = students.insert(new StudentInput("CT070322", "A", LocalDate.of(2004, 1, 1), null, null,
                LocalDate.of(2027, 1, 1)));
    }

    private static String code(Runnable action) {
        return assertThrows(ApiException.class, action::run).code();
    }

    @Test
    void should_create_account_with_hashed_temporary_password() {
        UserAdminService.Result result = service.create("admin", " CT070322 ", Role.STUDENT, studentId);

        assertEquals("ct070322", result.user().username());
        assertTrue(result.user().mustChangePassword());
        assertEquals(14, result.temporaryPassword().length());
        assertTrue(passwords.matches(result.temporaryPassword(), result.user().passwordHash()));
        assertFalse(result.toString().contains(result.temporaryPassword()));
        assertEquals(1, audit.entries.size());
    }

    @Test
    void should_require_student_record_for_student_role() {
        assertEquals("STUDENT_REQUIRED", code(() -> service.create("admin", "sv1", Role.STUDENT, null)));
        assertEquals("STUDENT_NOT_FOUND", code(() -> service.create("admin", "sv1", Role.STUDENT, 99L)));
    }

    @Test
    void should_reject_student_link_for_other_roles() {
        assertEquals("STUDENT_NOT_ALLOWED", code(() -> service.create("admin", "boss", Role.ADMIN, studentId)));
    }

    @Test
    void should_allow_one_account_per_student() {
        service.create("admin", "sv1", Role.STUDENT, studentId);

        assertEquals("STUDENT_HAS_ACCOUNT", code(() -> service.create("admin", "sv2", Role.STUDENT, studentId)));
    }

    @Test
    void should_reject_duplicate_or_malformed_username() {
        assertEquals("USERNAME_TAKEN", code(() -> service.create("admin", "ADMIN", Role.MANAGER, null)));
        assertEquals("INVALID_USERNAME", code(() -> service.create("admin", "a b", Role.MANAGER, null)));
    }

    @Test
    void should_forbid_actor_who_is_no_longer_an_active_admin() {
        users.disable(adminId);

        assertEquals("FORBIDDEN", code(() -> service.create("admin", "gate", Role.MANAGER, null)));
    }

    @Test
    void should_not_let_admin_modify_own_account() {
        assertEquals("CANNOT_MODIFY_SELF", code(() -> service.update("admin", adminId, true, false, null)));
    }

    @Test
    void should_lock_account_and_revoke_its_sessions() {
        long id = users.insert("gate", "x", Role.MANAGER, null, false);
        tokens.save(id, new byte[] {1}, Instant.now().plusSeconds(60));

        UserAdminService.Result result = service.update("admin", id, true, false, null);

        assertTrue(result.user().disabled());
        assertNotNull(tokens.findByHash(new byte[] {1}).orElseThrow().revokedAt());
    }

    @Test
    void should_change_role_between_staff_roles_only() {
        long gate = users.insert("gate", "x", Role.MANAGER, null, false);
        long student = users.insert("sv1", "x", Role.STUDENT, studentId, false);

        assertEquals(Role.ADMIN, service.update("admin", gate, null, false, Role.ADMIN).user().role());
        assertEquals("ROLE_NOT_CHANGEABLE", code(() -> service.update("admin", student, null, false, Role.ADMIN)));
        assertEquals("ROLE_NOT_CHANGEABLE", code(() -> service.update("admin", gate, null, false, Role.STUDENT)));
    }

    @Test
    void should_issue_new_temporary_password_on_reset() {
        long id = users.insert("gate", "x", Role.MANAGER, null, false);

        UserAdminService.Result result = service.update("admin", id, null, true, null);

        assertTrue(result.user().mustChangePassword());
        assertTrue(passwords.matches(result.temporaryPassword(), result.user().passwordHash()));
    }

    @Test
    void should_not_audit_when_nothing_changes() {
        long id = users.insert("gate", "x", Role.MANAGER, null, false);

        service.update("admin", id, false, false, Role.MANAGER);

        assertTrue(audit.entries.isEmpty());
    }
}
