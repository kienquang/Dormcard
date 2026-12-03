package vn.kma.ktx.auth;

/** Mot dong trong danh sach tai khoan; khong bao gio chua bam mat khau. */
public record UserSummary(long id, String username, Role role, Long studentId, String studentCode, String fullName,
        boolean mustChangePassword, boolean disabled) {
}
