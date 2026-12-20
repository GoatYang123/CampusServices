/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.annotation.PostConstruct
 *  org.slf4j.Logger
 *  org.slf4j.LoggerFactory
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {
    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
    private final String username;
    private final String password;

    public AdminAuthService(@Value(value="${campus.admin-username}") String username, @Value(value="${campus.admin-password}") String password) {
        this.username = username;
        this.password = password;
    }

    @PostConstruct
    void checkConfiguration() {
        if ("admin123".equals(this.password)) {
            log.warn("\u6b63\u5728\u4f7f\u7528\u9ed8\u8ba4\u7ba1\u7406\u5458\u5bc6\u7801\uff0c\u4ec5\u9650\u672c\u5730\u4f53\u9a8c\uff1b\u90e8\u7f72\u524d\u5fc5\u987b\u8bbe\u7f6e CAMPUS_ADMIN_PASSWORD");
        }
    }

    public boolean authenticate(String candidateUsername, String candidatePassword) {
        if (candidateUsername == null || candidatePassword == null) {
            return false;
        }
        boolean usernameMatches = MessageDigest.isEqual(this.username.getBytes(StandardCharsets.UTF_8), candidateUsername.getBytes(StandardCharsets.UTF_8));
        boolean passwordMatches = MessageDigest.isEqual(this.password.getBytes(StandardCharsets.UTF_8), candidatePassword.getBytes(StandardCharsets.UTF_8));
        return usernameMatches && passwordMatches;
    }
}
