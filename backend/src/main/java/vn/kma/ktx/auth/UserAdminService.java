package vn.kma.ktx.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;

/** Quan tri tai khoan: tao, doi vai tro, khoa, dat lai mat khau. */
@Service
public class UserAdminService {
    private static final Logger LOG = LoggerFactory.getLogger(UserAdminService.class);
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9._-]{3,64}");
    /** Bo cac ky tu de nham: 0 O, 1 l I. */
    private static final String PASSWORD_ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int TEMP_PASSWORD_LENGTH = 14;
    private static final String OBJECT_TYPE = "USER";

    /** temporaryPassword chi tra ve mot lan, khong luu va khong ghi log. */
    public record Result(UserAccount user, String temporaryPassword) {
        @Override
        public String toString() {
            return "Result[userId=" + user.id() + "]";
        }
    }

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final StudentRepository students;
    private final PasswordEncoder passwords;
    private final LoginThrottle throttle;
    private final AuditTrail audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public UserAdminService(UserRepository users, RefreshTokenRepository refreshTokens, StudentRepository students,
            PasswordEncoder passwords, LoginThrottle throttle, AuditTrail audit, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.students = students;
        this.passwords = passwords;
        this.throttle = throttle;
        this.audit = audit;
        this.clock = clock;
    }

    public List<UserSummary> list(Long studentId) {
        List<UserSummary> result = users.list(studentId);
        LOG.debug("Liet ke tai khoan, studentId={}, count={}", studentId, result.size());
        return result;
    }

    @Transactional
    public Result create(String actor, String username, Role role, Long studentId) {
        requireActiveAdmin(actor);
        String name = AuthService.normalize(username);
        if (!USERNAME.matcher(name).matches()) {
            throw rejected(HttpStatus.BAD_REQUEST, "INVALID_USERNAME", "Tên đăng nhập 3-64 ký tự a-z 0-9 . _ -");
        }
        requireStudentLink(role, studentId);
        if (users.findByUsername(name).isPresent()) {
            throw rejected(HttpStatus.CONFLICT, "USERNAME_TAKEN", "Tên đăng nhập đã tồn tại");
        }
        String temporary = newTemporaryPassword();
        long id = users.insert(name, passwords.encode(temporary), role, studentId, true);
        audit.record(actor, "CREATE_USER", OBJECT_TYPE, String.valueOf(id), "Tạo tài khoản vai trò " + role);
        LOG.info("Da tao tai khoan, userId={}, role={}, actor={}", id, role, actor);
        return new Result(require(id), temporary);
    }

    /** Moi thay doi deu thu hoi phien cua tai khoan do; access token da cap con hieu luc toi da 15 phut. */
    @Transactional
    public Result update(String actor, long id, Boolean disabled, boolean resetPassword, Role role) {
        long actorId = requireActiveAdmin(actor);
        UserAccount user = require(id);
        if (user.id() == actorId) {
            throw rejected(HttpStatus.BAD_REQUEST, "CANNOT_MODIFY_SELF", "Không tự sửa tài khoản của mình");
        }
        boolean changed = false;
        if (role != null && role != user.role()) {
            changeRole(actor, user, role);
            changed = true;
        }
        if (disabled != null && disabled != user.disabled()) {
            users.setDisabled(id, disabled);
            audit.record(actor, disabled ? "LOCK_USER" : "UNLOCK_USER", OBJECT_TYPE, String.valueOf(id),
                    disabled ? "Khóa tài khoản" : "Mở khóa tài khoản");
            changed = true;
        }
        String temporary = null;
        if (resetPassword) {
            temporary = newTemporaryPassword();
            users.updatePassword(id, passwords.encode(temporary), true);
            throttle.recordSuccess(user.username());
            audit.record(actor, "RESET_PASSWORD", OBJECT_TYPE, String.valueOf(id), "Đặt lại mật khẩu tạm");
            changed = true;
        }
        if (changed) {
            refreshTokens.revokeAllForUser(id, clock.instant());
            LOG.info("Da cap nhat tai khoan, userId={}, actor={}", id, actor);
        }
        return new Result(require(id), temporary);
    }

    /** Tai khoan sinh vien gan voi ho so nen khong doi qua lai voi vai tro khac. */
    private void changeRole(String actor, UserAccount user, Role role) {
        if (user.role() == Role.STUDENT || role == Role.STUDENT) {
            throw rejected(HttpStatus.BAD_REQUEST, "ROLE_NOT_CHANGEABLE",
                    "Tài khoản sinh viên không đổi vai trò; hãy tạo tài khoản riêng");
        }
        users.updateRole(user.id(), role);
        audit.record(actor, "CHANGE_ROLE", OBJECT_TYPE, String.valueOf(user.id()),
                "Đổi vai trò " + user.role() + " thành " + role);
    }

    /**
     * Khoa cac dong quan tri den het giao dich: hai quan tri khong the cung luc khoa nhau, va token cua nguoi vua bi
     * khoa khong sua duoc tai khoan nua.
     */
    private long requireActiveAdmin(String actor) {
        List<Long> admins = users.lockActiveAdminIds();
        return users.findByUsername(actor).map(UserAccount::id).filter(admins::contains)
                .orElseThrow(() -> rejected(HttpStatus.FORBIDDEN, "FORBIDDEN", "Không có quyền thực hiện"));
    }

    private void requireStudentLink(Role role, Long studentId) {
        if (role != Role.STUDENT) {
            if (studentId != null) {
                throw rejected(HttpStatus.BAD_REQUEST, "STUDENT_NOT_ALLOWED", "Vai trò này không gắn hồ sơ sinh viên");
            }
            return;
        }
        if (studentId == null) {
            throw rejected(HttpStatus.BAD_REQUEST, "STUDENT_REQUIRED", "Phải chọn hồ sơ sinh viên");
        }
        if (!students.existsById(studentId)) {
            throw rejected(HttpStatus.BAD_REQUEST, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên");
        }
        if (!users.list(studentId).isEmpty()) {
            throw rejected(HttpStatus.CONFLICT, "STUDENT_HAS_ACCOUNT", "Sinh viên đã có tài khoản");
        }
    }

    private UserAccount require(long id) {
        return users.findById(id)
                .orElseThrow(() -> rejected(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
    }

    private String newTemporaryPassword() {
        StringBuilder password = new StringBuilder(TEMP_PASSWORD_LENGTH);
        for (int i = 0; i < TEMP_PASSWORD_LENGTH; i++) {
            password.append(PASSWORD_ALPHABET.charAt(random.nextInt(PASSWORD_ALPHABET.length())));
        }
        return password.toString();
    }

    private static ApiException rejected(HttpStatus status, String code, String message) {
        LOG.warn("Tu choi thao tac tai khoan, code={}", code);
        return new ApiException(status, code, message);
    }
}
