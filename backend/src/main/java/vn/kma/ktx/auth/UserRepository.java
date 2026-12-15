package vn.kma.ktx.auth;

import java.util.Optional;

public interface UserRepository {
    Optional<UserAccount> findByUsername(String username);

    Optional<UserAccount> findById(long id);

    boolean existsWithRole(Role role);

    /** Them tai khoan, tra ve id. */
    long insert(String username, String passwordHash, Role role, Long studentId, boolean mustChangePassword);

    void updatePassword(long userId, String passwordHash, boolean mustChangePassword);

    /** Danh sach tai khoan; studentId khac null thi chi tai khoan cua sinh vien do. */
    java.util.List<UserSummary> list(Long studentId);

    void updateRole(long userId, Role role);

    void setDisabled(long userId, boolean disabled);

    /** Id cac quan tri con hoat dong, giu khoa cac dong nay den het giao dich. */
    java.util.List<Long> lockActiveAdminIds();
}
