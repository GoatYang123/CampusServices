/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpServletRequest
 *  jakarta.servlet.http.HttpServletResponse
 *  jakarta.servlet.http.HttpSession
 *  jakarta.validation.Valid
 *  jakarta.validation.constraints.NotBlank
 *  jakarta.validation.constraints.NotNull
 *  jakarta.validation.constraints.Size
 *  org.springframework.http.HttpStatus
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.RequestBody
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.repository.SettingsRepository;
import campus.melody.service.AdminAuthService;
import campus.melody.service.ForumModeratorService;
import campus.melody.service.DeploymentPrivileges;
import campus.melody.service.HashService;
import campus.melody.service.LoginSessionService;
import campus.melody.service.MediaStorageService;
import campus.melody.service.NameNormalizer;
import campus.melody.service.PersistentLoginService;
import campus.melody.service.SongService;
import campus.melody.service.StudentRegistrationService;
import campus.melody.service.StudentPasswordService;
import campus.melody.service.StudentService;
import campus.melody.service.TeacherService;
import campus.melody.service.TurnstileService;
import campus.melody.service.VolunteerService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value={"/api/auth"})
public class AuthController {
    private final StudentService students;
    private final StudentPasswordService passwords;
    private final AdminAuthService admins;
    private final SongService songs;
    private final HashService hashes;
    private final LoginSessionService loginSessions;
    private final StudentRegistrationService registrations;
    private final SettingsRepository settings;
    private final ForumModeratorService moderators;
    private final TurnstileService turnstile;
    private final MediaStorageService media;
    private final PersistentLoginService persistentLogins;
    private final TeacherService teachers;
    private final VolunteerService volunteers;
    private final DeploymentPrivileges privileges;

    public AuthController(StudentService studentService, AdminAuthService adminAuthService, SongService songService, HashService hashService, LoginSessionService loginSessionService, StudentRegistrationService studentRegistrationService, SettingsRepository settingsRepository, ForumModeratorService forumModeratorService, TurnstileService turnstileService, MediaStorageService mediaStorageService, PersistentLoginService persistentLoginService, TeacherService teacherService, VolunteerService volunteerService, DeploymentPrivileges deploymentPrivileges, StudentPasswordService passwords) {
        this.students = studentService;
        this.passwords = passwords;
        this.admins = adminAuthService;
        this.songs = songService;
        this.hashes = hashService;
        this.loginSessions = loginSessionService;
        this.registrations = studentRegistrationService;
        this.settings = settingsRepository;
        this.moderators = forumModeratorService;
        this.turnstile = turnstileService;
        this.media = mediaStorageService;
        this.persistentLogins = persistentLoginService;
        this.teachers = teacherService;
        this.volunteers = volunteerService;
        this.privileges = deploymentPrivileges;
    }

    @PostMapping(value={"/student/login"})
    public Map<String, Object> studentLogin(@Valid @RequestBody StudentLoginRequest studentLoginRequest, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        this.requireTurnstile(studentLoginRequest.turnstileToken(), "student-login", httpServletRequest);
        String string = this.students.authenticate(studentLoginRequest.name()).orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "\u59d3\u540d\u4e0d\u5728\u5b66\u751f\u540d\u5355\u4e2d\uff0c\u8bf7\u68c0\u67e5\u540e\u91cd\u8bd5"));
        this.passwords.verifyLogin(this.hashes.studentHash(string), studentLoginRequest.password());
        return ApiResponse.ok(this.startStudentSession(string, httpServletRequest, httpServletResponse));
    }

    @PostMapping("/student/password")
    public Map<String, Object> saveStudentPassword(@Valid @RequestBody StudentPasswordRequest body,
            HttpServletRequest request, HttpServletResponse response, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        if (session.getAttribute("TEACHER_NAME") != null || this.students.authenticate(student.name()).isEmpty()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Student accounts only. / 仅限在册学生设置密码");
        }
        this.passwords.save(student.hash(), body.currentPassword(), body.newPassword());
        // Rotate both cookies and the CSRF token, keeping any coexisting admin identity.
        return ApiResponse.ok(this.startStudentSession(student.name(), request, response));
    }

    @PostMapping(value={"/student/register"})
    public Map<String, Object> studentRegister(@Valid @RequestBody StudentRegistrationRequest studentRegistrationRequest, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        if (!this.settings.get().registrationOpen()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Registration is currently closed. Please contact the station administrator. / \u5f53\u524d\u6682\u672a\u5f00\u653e\u6ce8\u518c\uff0c\u8bf7\u8054\u7cfb\u5e7f\u64ad\u7ad9\u7ba1\u7406\u5458");
        }
        this.requireTurnstile(studentRegistrationRequest.turnstileToken(), "student-register", httpServletRequest);
        String string = this.registrations.register(studentRegistrationRequest.name(), studentRegistrationRequest.birthDate(), studentRegistrationRequest.password());
        return ApiResponse.ok(this.startStudentSession(string, httpServletRequest, httpServletResponse));
    }

    private Map<String, Object> startStudentSession(String string, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        HttpSession httpSession = this.renewSession(httpServletRequest);
        String string2 = this.hashes.studentHash(string);
        httpSession.removeAttribute("TEACHER_NAME");
        httpSession.setAttribute("STUDENT_HASH", (Object)string2);
        httpSession.setAttribute("STUDENT_NAME", (Object)string);
        this.persistentLogins.issue(string2, string, httpServletResponse);
        Map<String, Object> map = this.sessionData(httpSession);
        this.loginSessions.replace("student:" + string2, httpSession);
        return map;
    }

    @PostMapping(value={"/teacher/login"})
    public Map<String, Object> teacherLogin(@Valid @RequestBody TeacherLoginRequest request, HttpServletRequest httpServletRequest) {
        String name = this.teachers.authenticate(request.name(), request.password())
            .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "教师姓名或密码错误"));
        HttpSession session = this.renewSession(httpServletRequest);
        String hash = this.hashes.studentHash(name);
        session.setAttribute("STUDENT_HASH", hash);
        session.setAttribute("STUDENT_NAME", name);
        session.setAttribute("TEACHER_NAME", name);
        Map<String, Object> result = this.sessionData(session);
        this.loginSessions.replace("student:" + hash, session);
        return ApiResponse.ok(result);
    }

    @PostMapping(value={"/admin/login"})
    public Map<String, Object> adminLogin(@Valid @RequestBody AdminLoginRequest adminLoginRequest, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        if (!this.admins.authenticate(adminLoginRequest.username(), adminLoginRequest.password())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "\u7ba1\u7406\u5458\u8d26\u53f7\u6216\u5bc6\u7801\u9519\u8bef");
        }
        // 管理员与学生允许共存，不能撤销学生持久登录或清除其会话属性。
        HttpSession httpSession = this.renewSession(httpServletRequest);
        String string = adminLoginRequest.username().strip();
        httpSession.setAttribute("ADMIN_NAME", (Object)string);
        Map<String, Object> map = this.adminSessionData(httpSession);
        this.loginSessions.replace("admin:" + NameNormalizer.normalize(string), httpSession);
        return ApiResponse.ok(map);
    }

    @PostMapping(value={"/logout"})
    public Map<String, Object> logout(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        this.persistentLogins.revoke(httpServletRequest, httpServletResponse);
        HttpSession httpSession = httpServletRequest.getSession(false);
        if (httpSession != null) {
            // 主站退出只清除学生身份，保留同一浏览器中的管理员身份。
            httpSession.removeAttribute("STUDENT_HASH");
            httpSession.removeAttribute("STUDENT_NAME");
            httpSession.removeAttribute("TEACHER_NAME");
            httpSession.setAttribute("CSRF_TOKEN", AuthSupport.newCsrfToken());
        }
        return ApiResponse.ok(Map.of("loggedOut", true));
    }

    @PostMapping(value={"/admin/logout"})
    public Map<String, Object> adminLogout(HttpServletRequest httpServletRequest) {
        HttpSession httpSession = httpServletRequest.getSession(false);
        if (httpSession != null) {
            // 后台退出只清除管理员身份，不影响主站学生登录。
            httpSession.removeAttribute("ADMIN_NAME");
            httpSession.setAttribute("CSRF_TOKEN", AuthSupport.newCsrfToken());
        }
        return ApiResponse.ok(Map.of("loggedOut", true));
    }

    @GetMapping(value={"/admin/session"})
    public Map<String, Object> adminSession(HttpSession httpSession) {
        if (httpSession.getAttribute("CSRF_TOKEN") == null) {
            httpSession.setAttribute("CSRF_TOKEN", AuthSupport.newCsrfToken());
        }
        return ApiResponse.ok(this.adminSessionData(httpSession));
    }

    @GetMapping(value={"/session"})
    public Map<String, Object> session(HttpSession httpSession) {
        if (httpSession.getAttribute("CSRF_TOKEN") == null) {
            httpSession.setAttribute("CSRF_TOKEN", (Object)AuthSupport.newCsrfToken());
        }
        return ApiResponse.ok(this.sessionData(httpSession));
    }

    private Map<String, Object> sessionData(HttpSession httpSession) {
        LinkedHashMap<String, Object> linkedHashMap = new LinkedHashMap<String, Object>();
        String string = (String)httpSession.getAttribute("STUDENT_NAME");
        String string2 = (String)httpSession.getAttribute("STUDENT_HASH");
        String string3 = (String)httpSession.getAttribute("ADMIN_NAME");
        String teacher = (String)httpSession.getAttribute("TEACHER_NAME");
        linkedHashMap.put("authenticated", string != null || string3 != null || teacher != null);
        linkedHashMap.put("role", teacher != null ? "teacher" : (string != null ? "student" : (string3 != null ? "admin" : "guest")));
        linkedHashMap.put("name", teacher != null ? teacher : (string != null ? string : string3));
        if (string2 != null && teacher == null) {
            linkedHashMap.put("hasPassword", this.passwords.hasPassword(string2));
        }
        linkedHashMap.put("hasSubmitted", string2 != null && this.songs.hasSubmitted(string2));
        // 客户端据此区分“等待审核”和“审核已通过”，不暴露其他学生的投稿。
        linkedHashMap.put("submissionReviewStatus", string2 == null ? null : this.songs.submissionReviewStatus(string2));
        linkedHashMap.put("semesterSubmissionCount", string2 == null ? 0 : this.songs.semesterSubmissionCount(string2));
        linkedHashMap.put("semesterRequestLimit", this.settings.get().semesterRequestLimit());
        linkedHashMap.put("semesterKey", campus.melody.service.SongSemester.current().key());
        linkedHashMap.put("semesterLabel", campus.melody.service.SongSemester.current().label());
        linkedHashMap.put("forumModerator", teacher != null || (string2 != null && this.moderators.isModerator(string2)));
        linkedHashMap.put("songModerator", teacher != null || (string2 != null && this.moderators.isSongModerator(string2)));
        linkedHashMap.put("videoUploader", teacher != null || (string2 != null && this.moderators.isVideoUploader(string2)));
        linkedHashMap.put("canVolunteer", this.volunteers.canOperate(httpSession));
        // 仅返回当前会话的权限布尔值，不向客户端暴露部署名单。
        linkedHashMap.put("canPinForum", string != null && this.privileges.canPinForum(string));
        linkedHashMap.put("canMaintainAnyVolunteerTask", string != null && this.privileges.canMaintainAnyVolunteerTask(string));
        linkedHashMap.put("avatarUrl", string2 == null ? null : this.media.avatarUrl(string2));
        linkedHashMap.put("csrfToken", httpSession.getAttribute("CSRF_TOKEN"));
        return linkedHashMap;
    }

    private Map<String, Object> adminSessionData(HttpSession httpSession) {
        String admin = (String) httpSession.getAttribute("ADMIN_NAME");
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("authenticated", admin != null);
        result.put("role", admin == null ? "guest" : "admin");
        result.put("name", admin);
        result.put("superAdmin", admin != null && AuthSupport.isSuperAdmin(httpSession));
        result.put("csrfToken", httpSession.getAttribute("CSRF_TOKEN"));
        return result;
    }

    private void requireTurnstile(String string, String string2, HttpServletRequest httpServletRequest) {
        if (!this.turnstile.isEnabled()) {
            return;
        }
        if (string == null || string.isBlank() || !this.turnstile.verify(string, string2, httpServletRequest.getRemoteAddr())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Human verification failed or expired. Please try again. / \u4eba\u673a\u9a8c\u8bc1\u5931\u8d25\u6216\u5df2\u8fc7\u671f\uff0c\u8bf7\u91cd\u65b0\u9a8c\u8bc1");
        }
    }

    private HttpSession renewSession(HttpServletRequest httpServletRequest) {
        HttpSession httpSession = httpServletRequest.getSession(true);
        // 仅轮换会话 ID 防止固定会话攻击，保留另一身份所需的属性。
        httpServletRequest.changeSessionId();
        httpSession.setAttribute("CSRF_TOKEN", (Object)AuthSupport.newCsrfToken());
        return httpSession;
    }

    public record StudentLoginRequest(
        @NotBlank(message="请输入学生姓名") @Size(max=80) String name,
        @Size(max=128, message="Password too long / 密码过长") String password,
        @Size(max=2048, message="Invalid verification token / 验证令牌无效") String turnstileToken) {}

    public record StudentRegistrationRequest(
        @NotBlank(message="Student name is required / 学生姓名不能为空") @Size(max=80) String name,
        @NotNull(message="Birth date is required / 请选择生日") LocalDate birthDate,
        @NotBlank(message="Password is required / 请设置密码") @Size(min=8, max=128, message="Use 8–128 characters / 密码需为 8–128 个字符") String password,
        @Size(max=2048, message="Invalid verification token / 验证令牌无效") String turnstileToken) {}

    public record StudentPasswordRequest(
        @Size(max=128, message="Password too long / 密码过长") String currentPassword,
        @NotBlank(message="Password is required / 请设置密码") @Size(min=8, max=128, message="Use 8–128 characters / 密码需为 8–128 个字符") String newPassword) {}

    public record TeacherLoginRequest(@NotBlank(message="Teacher name is required / 请输入教师姓名") @Size(max=80, message="Teacher names are limited to 80 characters / 教师姓名最多 80 个字符") String name, @NotBlank(message="Teacher password is required / 请输入教师密码") @Size(max=200, message="Invalid teacher password / 教师密码无效") String password) {
    }

    public record AdminLoginRequest(@NotBlank(message="\u8bf7\u8f93\u5165\u7ba1\u7406\u5458\u8d26\u53f7") @Size(max=80) @NotBlank(message="\u8bf7\u8f93\u5165\u7ba1\u7406\u5458\u8d26\u53f7") @Size(max=80) String username, @NotBlank(message="\u8bf7\u8f93\u5165\u7ba1\u7406\u5458\u5bc6\u7801") @Size(max=200) @NotBlank(message="\u8bf7\u8f93\u5165\u7ba1\u7406\u5458\u5bc6\u7801") @Size(max=200) String password) {
    }
}
