package campus.melody.web;

import campus.melody.repository.SettingsRepository;
import campus.melody.service.AdminAuthService;
import campus.melody.service.ForumModeratorService;
import campus.melody.service.HashService;
import campus.melody.service.LoginSessionService;
import campus.melody.service.NameNormalizer;
import campus.melody.service.SongService;
import campus.melody.service.StudentRegistrationService;
import campus.melody.service.StudentService;
import campus.melody.service.TurnstileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final StudentService students;
    private final AdminAuthService admins;
    private final SongService songs;
    private final HashService hashes;
    private final LoginSessionService loginSessions;
    private final StudentRegistrationService registrations;
    private final SettingsRepository settings;
    private final ForumModeratorService moderators;
    private final TurnstileService turnstile;

    public AuthController(StudentService students, AdminAuthService admins, SongService songs,
                          HashService hashes, LoginSessionService loginSessions,
                          StudentRegistrationService registrations, SettingsRepository settings,
                          ForumModeratorService moderators, TurnstileService turnstile) {
        this.students = students;
        this.admins = admins;
        this.songs = songs;
        this.hashes = hashes;
        this.loginSessions = loginSessions;
        this.registrations = registrations;
        this.settings = settings;
        this.moderators = moderators;
        this.turnstile = turnstile;
    }

    @PostMapping("/student/login")
    public Map<String, Object> studentLogin(@Valid @RequestBody StudentLoginRequest body,
                                            HttpServletRequest request) {
        requireTurnstile(body.turnstileToken(), "student-login", request);
        String name = students.authenticate(body.name())
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "姓名不在学生名单中，请检查后重试"));
        return ApiResponse.ok(startStudentSession(name, request));
    }

    @PostMapping("/student/register")
    public Map<String, Object> studentRegister(@Valid @RequestBody StudentRegistrationRequest body,
                                               HttpServletRequest request) {
        if (!settings.get().registrationOpen()) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                    "Registration is currently closed. Please contact the station administrator. / 当前暂未开放注册，请联系广播站管理员");
        }
        requireTurnstile(body.turnstileToken(), "student-register", request);
        String name = registrations.register(body.name(), body.birthDate());
        return ApiResponse.ok(startStudentSession(name, request));
    }

    private Map<String, Object> startStudentSession(String name, HttpServletRequest request) {
        HttpSession session = replaceSession(request);
        String studentHash = hashes.studentHash(name);
        session.setAttribute(AuthSupport.STUDENT_HASH, studentHash);
        session.setAttribute(AuthSupport.STUDENT_NAME, name);
        Map<String, Object> data = sessionData(session);
        loginSessions.replace("student:" + studentHash, session);
        return data;
    }

    @PostMapping("/admin/login")
    public Map<String, Object> adminLogin(@Valid @RequestBody AdminLoginRequest body,
                                          HttpServletRequest request) {
        if (!admins.authenticate(body.username(), body.password())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "管理员账号或密码错误");
        }
        HttpSession session = replaceSession(request);
        String username = body.username().strip();
        session.setAttribute(AuthSupport.ADMIN_NAME, username);
        Map<String, Object> data = sessionData(session);
        loginSessions.replace("admin:" + NameNormalizer.normalize(username), session);
        return ApiResponse.ok(data);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ApiResponse.ok(Map.of("loggedOut", true));
    }

    @GetMapping("/session")
    public Map<String, Object> session(HttpSession session) {
        if (session.getAttribute(AuthSupport.CSRF_TOKEN) == null) {
            session.setAttribute(AuthSupport.CSRF_TOKEN, AuthSupport.newCsrfToken());
        }
        return ApiResponse.ok(sessionData(session));
    }

    private Map<String, Object> sessionData(HttpSession session) {
        Map<String, Object> result = new LinkedHashMap<>();
        String studentName = (String) session.getAttribute(AuthSupport.STUDENT_NAME);
        String studentHash = (String) session.getAttribute(AuthSupport.STUDENT_HASH);
        String adminName = (String) session.getAttribute(AuthSupport.ADMIN_NAME);
        result.put("authenticated", studentName != null || adminName != null);
        result.put("role", adminName != null ? "admin" : studentName != null ? "student" : "guest");
        result.put("name", adminName != null ? adminName : studentName);
        result.put("hasSubmitted", studentHash != null && songs.hasSubmitted(studentHash));
        result.put("forumModerator", studentHash != null && moderators.isModerator(studentHash));
        result.put("csrfToken", session.getAttribute(AuthSupport.CSRF_TOKEN));
        return result;
    }

    private void requireTurnstile(String token, String action, HttpServletRequest request) {
        if (!turnstile.isEnabled()) return;
        if (token == null || token.isBlank() || !turnstile.verify(token, action, request.getRemoteAddr())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED,
                    "Human verification failed or expired. Please try again. / 人机验证失败或已过期，请重新验证");
        }
    }

    private HttpSession replaceSession(HttpServletRequest request) {
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession session = request.getSession(true);
        session.setAttribute(AuthSupport.CSRF_TOKEN, AuthSupport.newCsrfToken());
        return session;
    }

    public record StudentLoginRequest(
            @NotBlank(message = "请输入学生姓名") @Size(max = 80, message = "姓名最多 80 个字符") String name,
            @Size(max = 2048, message = "Invalid verification token / 验证令牌无效") String turnstileToken) {
    }

    public record StudentRegistrationRequest(
            @NotBlank(message = "Student name is required / 请输入学生姓名")
            @Size(max = 80, message = "Student names are limited to 80 characters / 学生姓名最多 80 个字符")
            String name,
            @NotNull(message = "Birth date is required / 请选择生日") LocalDate birthDate,
            @Size(max = 2048, message = "Invalid verification token / 验证令牌无效") String turnstileToken) {
    }

    public record AdminLoginRequest(
            @NotBlank(message = "请输入管理员账号") @Size(max = 80) String username,
            @NotBlank(message = "请输入管理员密码") @Size(max = 200) String password) {
    }

}
