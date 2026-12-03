package vn.kma.ktx.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.security.SecurityProperties;

/** Tao quan tri vien dau tien khi he thong chua co ai; mat khau cau hinh la mat khau tam, phai doi ngay. */
@Component
// Chay truoc cac runner khac (nap du lieu demo can co quan tri vien).
@Order(1)
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final SecurityProperties properties;
    private final AuditTrail audit;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwords, SecurityProperties properties,
            AuditTrail audit) {
        this.users = users;
        this.passwords = passwords;
        this.properties = properties;
        this.audit = audit;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsWithRole(Role.ADMIN)) {
            return;
        }
        SecurityProperties.BootstrapAdmin admin = properties.bootstrapAdmin();
        if (admin == null || !admin.isConfigured()) {
            LOG.warn("Chua co quan tri vien: dat ktx.security.bootstrap-admin.username va password roi chay lai");
            return;
        }
        String username = AuthService.normalize(admin.username());
        long id = users.insert(username, passwords.encode(admin.password()), Role.ADMIN, null, true);
        audit.record("system", "CREATE_USER", "USER", String.valueOf(id), "Tạo quản trị viên đầu tiên");
        LOG.info("Da tao quan tri vien dau tien, userId={}", id);
    }
}
