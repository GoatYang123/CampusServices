/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.annotation.PostConstruct
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {
    private final String username;
    private final String password;
    private final String additionalUsername;
    private final String additionalPassword;

    public AdminAuthService(@Value(value="${campus.admin-username}") String username,
        @Value(value="${campus.admin-password}") String password,
        @Value(value="${campus.admin-additional-username:}") String additionalUsername,
        @Value(value="${campus.admin-additional-password:}") String additionalPassword) {
        this.username = username;
        this.password = password;
        this.additionalUsername = additionalUsername;
        this.additionalPassword = additionalPassword;
    }

    @Value("${campus.local-preview:false}")
    private boolean localPreview;

    @PostConstruct
    void checkConfiguration() {
        if (this.username == null || this.username.isBlank()) {
            throw new IllegalStateException("CAMPUS_ADMIN_USERNAME must be configured before startup");
        }
        if (this.password == null || this.password.isBlank()) {
            throw new IllegalStateException("CAMPUS_ADMIN_PASSWORD must be configured before startup");
        }
        if (!localPreview && ("admin123".equals(password) || "admin123".equals(additionalPassword))) {
            throw new IllegalStateException("The demo administrator password is for local preview only");
        }
    }

    public boolean authenticate(String candidateUsername, String candidatePassword) {
        if (candidateUsername == null || candidatePassword == null) {
            return false;
        }
        boolean primaryMatches = matches(this.username, this.password, candidateUsername, candidatePassword);
        // 第二管理员完全由服务器私密环境配置，仓库不保存真实账号或密码。
        boolean additionalConfigured = this.additionalUsername != null && !this.additionalUsername.isBlank()
            && this.additionalPassword != null && !this.additionalPassword.isBlank();
        boolean additionalMatches = additionalConfigured
            && matches(this.additionalUsername, this.additionalPassword, candidateUsername, candidatePassword);
        return primaryMatches || additionalMatches;
    }

    private boolean matches(String expectedUsername, String expectedPassword,
        String candidateUsername, String candidatePassword) {
        boolean usernameMatches = MessageDigest.isEqual(expectedUsername.getBytes(StandardCharsets.UTF_8), candidateUsername.getBytes(StandardCharsets.UTF_8));
        boolean passwordMatches = MessageDigest.isEqual(expectedPassword.getBytes(StandardCharsets.UTF_8), candidatePassword.getBytes(StandardCharsets.UTF_8));
        return usernameMatches && passwordMatches;
    }
}
