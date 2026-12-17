package campus.melody.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class AdminAuthService {
    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
    private final String username;
    private final String password;

    public AdminAuthService(@Value("${campus.admin-username}") String username,
                            @Value("${campus.admin-password}") String password) {
        this.username = username;
        this.password = password;
    }

    @PostConstruct
    void checkConfiguration() {
        if ("admin123".equals(password)) {
            log.warn("正在使用默认管理员密码，仅限本地体验；部署前必须设置 CAMPUS_ADMIN_PASSWORD");
        }
    }

    public boolean authenticate(String candidateUsername, String candidatePassword) {
        if (candidateUsername == null || candidatePassword == null) {
            return false;
        }
        boolean usernameMatches = MessageDigest.isEqual(
                username.getBytes(StandardCharsets.UTF_8),
                candidateUsername.getBytes(StandardCharsets.UTF_8));
        boolean passwordMatches = MessageDigest.isEqual(
                password.getBytes(StandardCharsets.UTF_8),
                candidatePassword.getBytes(StandardCharsets.UTF_8));
        return usernameMatches && passwordMatches;
    }
}
