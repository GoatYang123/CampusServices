/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.http.HttpStatus
 */
package campus.melody.web;

import campus.melody.service.DeploymentPrivileges;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public final class AuthSupport {
    public static final String STUDENT_HASH = "STUDENT_HASH";
    public static final String STUDENT_NAME = "STUDENT_NAME";
    public static final String ADMIN_NAME = "ADMIN_NAME";
    public static final String CSRF_TOKEN = "CSRF_TOKEN";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static DeploymentPrivileges deploymentPrivileges;

    public AuthSupport() {
    }

    @Autowired
    public void setDeploymentPrivileges(DeploymentPrivileges privileges) {
        AuthSupport.deploymentPrivileges = privileges;
    }

    public static StudentIdentity requireStudent(HttpSession session) {
        String hash = (String)session.getAttribute(STUDENT_HASH);
        String name = (String)session.getAttribute(STUDENT_NAME);
        if (hash == null || name == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "\u8bf7\u5148\u4f7f\u7528\u5b66\u751f\u59d3\u540d\u767b\u5f55");
        }
        return new StudentIdentity(hash, name);
    }

    public static StudentIdentity optionalStudent(HttpSession session) {
        String hash = (String)session.getAttribute(STUDENT_HASH);
        String name = (String)session.getAttribute(STUDENT_NAME);
        return hash == null || name == null ? null : new StudentIdentity(hash, name);
    }

    public static String requireAdmin(HttpSession session) {
        String admin = (String)session.getAttribute(ADMIN_NAME);
        if (admin == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "\u8bf7\u5148\u767b\u5f55\u7ba1\u7406\u5458\u540e\u53f0");
        }
        return admin;
    }

    // 超级管理员由服务器私密环境配置，其他管理员保留普通后台能力。
    public static boolean isSuperAdmin(HttpSession session) {
        String admin = (String)session.getAttribute(ADMIN_NAME);
        return admin != null && deploymentPrivileges != null && deploymentPrivileges.isSuperAdmin(admin);
    }

    public static String requireSuperAdmin(HttpSession session) {
        String admin = requireAdmin(session);
        if (!isSuperAdmin(session)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "仅指定超级管理员可以修改网站皮肤");
        }
        return admin;
    }

    public static String newCsrfToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record StudentIdentity(String hash, String name) {
    }
}
