package campus.melody.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;

import java.security.SecureRandom;
import java.util.Base64;

public final class AuthSupport {
    public static final String STUDENT_HASH = "STUDENT_HASH";
    public static final String STUDENT_NAME = "STUDENT_NAME";
    public static final String ADMIN_NAME = "ADMIN_NAME";
    public static final String CSRF_TOKEN = "CSRF_TOKEN";
    private static final SecureRandom RANDOM = new SecureRandom();

    private AuthSupport() {
    }

    public static StudentIdentity requireStudent(HttpSession session) {
        String hash = (String) session.getAttribute(STUDENT_HASH);
        String name = (String) session.getAttribute(STUDENT_NAME);
        if (hash == null || name == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "请先使用学生姓名登录");
        }
        return new StudentIdentity(hash, name);
    }

    public static StudentIdentity optionalStudent(HttpSession session) {
        String hash = (String) session.getAttribute(STUDENT_HASH);
        String name = (String) session.getAttribute(STUDENT_NAME);
        return hash == null || name == null ? null : new StudentIdentity(hash, name);
    }

    public static String requireAdmin(HttpSession session) {
        String admin = (String) session.getAttribute(ADMIN_NAME);
        if (admin == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "请先登录管理员后台");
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
