package vn.kma.ktx.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Cau hinh ktx.security.*; thieu khoa JWT thi ung dung khong khoi dong. */
@ConfigurationProperties("ktx.security")
public record SecurityProperties(String jwtSecret, @DefaultValue("15m") Duration accessTokenLifetime,
        @DefaultValue("7d") Duration refreshTokenLifetime, BootstrapAdmin bootstrapAdmin) {

    private static final int MIN_SECRET_BYTES = 32;

    public record BootstrapAdmin(String username, String password) {
        public boolean isConfigured() {
            return username != null && !username.isBlank() && password != null && !password.isBlank();
        }

        @Override
        public String toString() {
            return "BootstrapAdmin[username=" + username + "]";
        }
    }

    public SecurityProperties {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("Dat ktx.security.jwt-secret (it nhat " + MIN_SECRET_BYTES
                    + " byte) trong application-local.yml hoac bien moi truong KTX_JWT_SECRET");
        }
    }

    @Override
    public String toString() {
        return "SecurityProperties[accessTokenLifetime=" + accessTokenLifetime + "]";
    }
}
