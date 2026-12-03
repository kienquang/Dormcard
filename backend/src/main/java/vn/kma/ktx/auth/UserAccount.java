package vn.kma.ktx.auth;

/** Tai khoan dang nhap; studentId chi co voi vai tro STUDENT. */
public record UserAccount(long id, String username, String passwordHash, Role role, Long studentId,
        boolean mustChangePassword, boolean disabled) {

    /** Khong in bam mat khau khi ghi log. */
    @Override
    public String toString() {
        return "UserAccount[id=" + id + ", username=" + username + ", role=" + role + "]";
    }
}
