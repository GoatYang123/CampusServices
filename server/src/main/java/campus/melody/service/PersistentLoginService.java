/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.Cookie
 *  jakarta.servlet.http.HttpServletRequest
 *  jakarta.servlet.http.HttpServletResponse
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.http.ResponseCookie
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.service.HashService;
import campus.melody.service.LoginSessionService;
import campus.melody.service.StudentService;
import campus.melody.web.AuthSupport;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class PersistentLoginService {
    public static final String COOKIE_NAME = "HBIC_AUTH";
    public static final Duration LOGIN_LIFETIME = Duration.ofDays(14L);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final StudentService students;
    private final HashService hashes;
    private final LoginSessionService loginSessions;
    private final boolean secureCookie;

    public PersistentLoginService(JdbcTemplate jdbcTemplate, StudentService studentService, HashService hashService, LoginSessionService loginSessionService, @Value(value="${campus.auth.secure-cookie:true}") boolean bl) {
        this.jdbc = jdbcTemplate;
        this.students = studentService;
        this.hashes = hashService;
        this.loginSessions = loginSessionService;
        this.secureCookie = bl;
    }

    public void issue(String string, String string2, HttpServletResponse httpServletResponse) {
        byte[] byArray = new byte[32];
        RANDOM.nextBytes(byArray);
        String string3 = Base64.getUrlEncoder().withoutPadding().encodeToString(byArray);
        Instant instant = Instant.now();
        Instant instant2 = instant.plus(LOGIN_LIFETIME);
        this.jdbc.update("DELETE FROM persistent_login_tokens WHERE student_hash = ? OR expires_at <= ?", new Object[]{string, Timestamp.from(instant)});
        this.jdbc.update("INSERT INTO persistent_login_tokens\n    (token_hash, student_hash, student_name, created_at, expires_at)\nVALUES (?, ?, ?, ?, ?)\n", new Object[]{PersistentLoginService.sha256(string3), string, string2, Timestamp.from(instant), Timestamp.from(instant2)});
        this.writeCookie(httpServletResponse, string3, LOGIN_LIFETIME);
    }

    public boolean restore(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        HttpSession httpSession = httpServletRequest.getSession(false);
        if (httpSession != null && (httpSession.getAttribute("STUDENT_HASH") != null || httpSession.getAttribute("ADMIN_NAME") != null)) {
            return false;
        }
        String string = this.readToken(httpServletRequest);
        if (string == null) {
            return false;
        }
        List list = this.jdbc.query("SELECT student_hash, student_name FROM persistent_login_tokens\nWHERE token_hash = ? AND expires_at > ?\n", (resultSet, n) -> new TokenRecord(resultSet.getString(1), resultSet.getString(2)), new Object[]{PersistentLoginService.sha256(string), Timestamp.from(Instant.now())});
        if (list.size() != 1) {
            this.revoke(httpServletRequest, httpServletResponse);
            return false;
        }
        TokenRecord tokenRecord = (TokenRecord)list.get(0);
        Optional<String> optional = this.students.authenticate(tokenRecord.studentName());
        if (optional.isEmpty() || !this.hashes.studentHash(optional.get()).equals(tokenRecord.studentHash())) {
            this.jdbc.update("DELETE FROM persistent_login_tokens WHERE token_hash = ?", new Object[]{PersistentLoginService.sha256(string)});
            this.clearCookie(httpServletResponse);
            return false;
        }
        HttpSession httpSession2 = httpServletRequest.getSession(false);
        if (httpSession2 != null) {
            httpSession2.invalidate();
        }
        HttpSession httpSession3 = httpServletRequest.getSession(true);
        httpSession3.setAttribute("STUDENT_HASH", (Object)tokenRecord.studentHash());
        httpSession3.setAttribute("STUDENT_NAME", (Object)optional.get());
        httpSession3.setAttribute("CSRF_TOKEN", (Object)AuthSupport.newCsrfToken());
        this.loginSessions.replace("student:" + tokenRecord.studentHash(), httpSession3);
        return true;
    }

    public void revoke(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        String string = this.readToken(httpServletRequest);
        if (string != null) {
            this.jdbc.update("DELETE FROM persistent_login_tokens WHERE token_hash = ?", new Object[]{PersistentLoginService.sha256(string)});
        }
        this.clearCookie(httpServletResponse);
    }

    public void revokeStudent(String string) {
        if (string != null && !string.isBlank()) {
            this.jdbc.update("DELETE FROM persistent_login_tokens WHERE student_hash = ?", new Object[]{string});
        }
    }

    private String readToken(HttpServletRequest httpServletRequest) {
        Cookie[] cookieArray = httpServletRequest.getCookies();
        if (cookieArray == null) {
            return null;
        }
        for (Cookie cookie : cookieArray) {
            String string;
            if (!COOKIE_NAME.equals(cookie.getName()) || (string = cookie.getValue()) == null || !string.matches("[A-Za-z0-9_-]{43}")) continue;
            return string;
        }
        return null;
    }

    private void clearCookie(HttpServletResponse httpServletResponse) {
        this.writeCookie(httpServletResponse, "", Duration.ZERO);
    }

    private void writeCookie(HttpServletResponse httpServletResponse, String string, Duration duration) {
        ResponseCookie responseCookie = ResponseCookie.from((String)COOKIE_NAME, (String)string).httpOnly(true).secure(this.secureCookie).sameSite("Lax").path("/").maxAge(duration).build();
        httpServletResponse.addHeader("Set-Cookie", responseCookie.toString());
    }

    private static String sha256(String string) {
        try {
            byte[] byArray = MessageDigest.getInstance("SHA-256").digest(string.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(byArray);
        }
        catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is unavailable", noSuchAlgorithmException);
        }
    }

    private record TokenRecord(String studentHash, String studentName) {
    }
}
