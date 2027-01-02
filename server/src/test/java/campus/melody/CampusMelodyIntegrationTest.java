package campus.melody;

import campus.melody.repository.SongRepository;
import campus.melody.repository.SongSchemaMigration;
import campus.melody.service.ForumAiModerator;
import campus.melody.service.SongService;
import campus.melody.service.StudentService;
import campus.melody.service.TurnstileService;
import campus.melody.service.UpdateLogService;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CampusMelodyIntegrationTest {
    private static final Path TEST_ROSTER = Path.of("src/test/resources/students.txt");
    private static final String ORIGINAL_TEST_ROSTER = "张三\n李四\n王五\n赵六\n陈晨\n林晓\n";
    private static final String GPA_REQUEST = """
            {
              "subject": "Mathematics",
              "target": 80,
              "assessments": [
                {"name": "Quiz 1", "category": "QUIZ", "weight": 10, "score": 85},
                {"name": "Assignment 1", "category": "ASSIGNMENT", "weight": 20, "score": 88},
                {"name": "Project 1", "category": "PROJECT", "weight": 20, "score": null}
              ]
            }
            """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired SongService songService;
    @Autowired SongRepository songRepository;
    @Autowired StudentService studentService;
    @Autowired campus.melody.service.TeacherService teacherService;
    @Autowired UpdateLogService updateLogService;
    @MockitoBean ForumAiModerator forumAiModerator;
    @MockitoBean TurnstileService turnstileService;

    @BeforeEach
    void cleanDatabase() {
        when(forumAiModerator.moderate(anyString())).thenReturn(new ForumAiModerator.Decision(
                ForumAiModerator.DecisionType.APPROVE, "Safe test content / 测试内容安全", 0.99, "deepseek-flash"));
        jdbc.update("DELETE FROM forum_moderators");
        jdbc.update("DELETE FROM song_moderators");
        jdbc.update("DELETE FROM forum_comments");
        jdbc.update("DELETE FROM forum_post_likes");
        jdbc.update("DELETE FROM forum_posts");
        jdbc.update("DELETE FROM gpa_assessments");
        jdbc.update("DELETE FROM gpa_courses");
        jdbc.update("DELETE FROM song_votes");
        jdbc.update("DELETE FROM operation_logs");
        jdbc.update("DELETE FROM song_requests");
        jdbc.update("DELETE FROM volunteer_participations");
        jdbc.update("DELETE FROM volunteer_cancellations");
        jdbc.update("DELETE FROM volunteer_tasks");
        jdbc.update("DELETE FROM volunteer_student_access");
        jdbc.update("DELETE FROM teachers");
        jdbc.update("DELETE FROM student_profiles");
        jdbc.update("DELETE FROM student_passwords");
        jdbc.update("DELETE FROM student_registrations");
        jdbc.update("UPDATE app_settings SET site_name = '校园服务', site_description = 'Campus services, all in one place.', registration_open = TRUE, requests_open = TRUE, votes_open = TRUE, forum_open = TRUE, melody_open = TRUE, volunteer_open = TRUE, cafeteria_open = TRUE, gpa_open = TRUE, song_review_required = TRUE, semester_request_limit = 1, volunteer_graduation_hours = 40, site_skin = 'LIGHT' WHERE id = 1");
    }

    @AfterEach
    void restoreTestRoster() throws Exception {
        Files.writeString(TEST_ROSTER, ORIGINAL_TEST_ROSTER, StandardCharsets.UTF_8);
        studentService.reload();
    }

    @Test
    void turnstileProtectsStudentLoginAndRegistrationWithoutExposingSecret() throws Exception {
        when(turnstileService.isEnabled()).thenReturn(true);
        when(turnstileService.getSiteKey()).thenReturn("public-site-key");
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.turnstileEnabled").value(true))
                .andExpect(jsonPath("$.data.turnstileSiteKey").value("public-site-key"))
                .andExpect(jsonPath("$.data.turnstileSecretKey").doesNotExist());

        mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "张三"))))
                .andExpect(status().isUnauthorized());
        when(turnstileService.verify(any(), eq("student-login"), any())).thenReturn(false);
        mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "张三", "turnstileToken", "invalid-token"))))
                .andExpect(status().isUnauthorized());
        when(turnstileService.verify(any(), eq("student-login"), any())).thenReturn(true);
        mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "张三", "turnstileToken", "valid-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("张三"));

        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "验证注册", "birthDate", "2007-01-02"))))
                .andExpect(status().isUnauthorized());
        when(turnstileService.verify(any(), eq("student-register"), any())).thenReturn(true);
        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "验证注册", "birthDate", "2007-01-02", "turnstileToken", "valid-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("验证注册"));

        String home = mvc.perform(get("/index.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String gpa = mvc.perform(get("/gpa.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(home).contains("turnstile.js", "id=\"login-turnstile\"", "id=\"register-turnstile\"");
        assertThat(gpa).contains("turnstile.js", "id=\"gpa-turnstile\"");
    }

    @Test
    void onlyStudentsInTxtCanLogin() throws Exception {
        mvc.perform(post("/api/auth/student/login")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"名单外学生\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        Login login = login("张三");
        assertThat(login.session.getAttribute(AuthSupport.STUDENT_HASH).toString()).hasSize(64);
        assertThat(login.session.getAttribute(AuthSupport.STUDENT_NAME)).isEqualTo("张三");
    }

    @Test
void passwordSetupIsOnlyAvailableToStudentsAndBothLoginViewsUseIt() throws Exception {
        teacherService.add("测试教师");
        MvcResult teacher = mvc.perform(post("/api/auth/teacher/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"测试教师\",\"password\":\"test-teacher-password\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.hasPassword").doesNotExist())
            .andReturn();
        MockHttpSession session = (MockHttpSession) teacher.getRequest().getSession(false);
        mvc.perform(post("/api/auth/student/password").session(session)
                .header("X-CSRF-Token", session.getAttribute(AuthSupport.CSRF_TOKEN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"example-password\"}"))
            .andExpect(status().isForbidden());
        for (String path : java.util.List.of("/index.html", "/gpa.html")) {
            String html = mvc.perform(get(path)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).contains("student-password.js", "password-banner", "password-form", "class=\"gpa-account\" hidden", "saved-courses");
            if (path.equals("/index.html")) {
                assertThat(html).contains("student-password", "register-password", "account-password-button",
                    "register-confirm-password", "forum-feed.css", "campus-ui").doesNotContain("gpa-login-form");
            } else {
                assertThat(html).contains("gpa-open-login", "gpa-login-dialog", "gpa-password");
            }
        }
    }

    @Test
    void registrationRequiresPasswordAndRejectsBlankOrShortValues() throws Exception {
        for (String fields : java.util.List.of("", ",\"password\":\"1234567\"", ",\"password\":\"        \"")) {
            mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"新同学\",\"birthDate\":\"2008-01-01\"" + fields + "}"))
                .andExpect(status().isBadRequest());
        }
        assertThat(studentService.authenticate("新同学")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_passwords", Long.class)).isZero();
    }

    @Test
    void rosterStudentCanOptInAndChangePasswordOnlyWithCurrentPassword() throws Exception {
        Login student = login("张三");
        mvc.perform(get("/api/auth/session").session(student.session))
            .andExpect(jsonPath("$.data.hasPassword").value(false));
        String url = "/api/auth/student/password";
        String set = "{\"newPassword\":\"first-example\"}";
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(set))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(url).session(student.session).contentType(MediaType.APPLICATION_JSON).content(set))
            .andExpect(status().isForbidden());
        mvc.perform(post(url).session(student.session).header("X-CSRF-Token", student.csrf)
                .contentType(MediaType.APPLICATION_JSON).content(set))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.hasPassword").value(true))
            .andExpect(jsonPath("$.data.password").doesNotExist());
        String csrf = student.session.getAttribute(AuthSupport.CSRF_TOKEN).toString();
        assertThat(csrf).isNotEqualTo(student.csrf);
        for (String password : java.util.List.of("", "incorrect")) {
            mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(java.util.Map.of("name", "张三", "password", password))))
                .andExpect(status().isUnauthorized());
            mvc.perform(post(url).session(student.session).header("X-CSRF-Token", csrf)
                    .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(
                        java.util.Map.of("currentPassword", password, "newPassword", "second-example"))))
                .andExpect(status().isForbidden());
        }
        Login returning = login("张三", "first-example");
        mvc.perform(post(url).session(returning.session).header("X-CSRF-Token", returning.csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"first-example\",\"newPassword\":\"second-example\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.hasPassword").value(true));
        mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"张三\",\"password\":\"first-example\"}"))
            .andExpect(status().isUnauthorized());
        login("张三", "second-example");
        login("李四");
    }

    @Test
    void studentCanRegisterWithNameAndBirthDateAndAdminDeleteCleansRegistration() throws Exception {
        Login registered = register("注册测试", "2008-05-20");
        String studentHash = registered.session.getAttribute(AuthSupport.STUDENT_HASH).toString();

        assertThat(studentHash).hasSize(64);
        assertThat(jdbc.queryForObject("SELECT password_hash FROM student_passwords WHERE student_hash = ?",
                String.class, studentHash)).hasSize(64).doesNotContain("example-password");
        assertThat(jdbc.queryForObject("SELECT student_name FROM student_registrations WHERE student_hash = ?",
                String.class, studentHash)).isEqualTo("注册测试");
        assertThat(jdbc.queryForObject("SELECT birth_date FROM student_registrations WHERE student_hash = ?",
                java.sql.Date.class, studentHash).toLocalDate()).isEqualTo(LocalDate.of(2008, 5, 20));
        mvc.perform(get("/api/auth/session").session(registered.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.birthDate").doesNotExist());

        mvc.perform(post("/api/auth/logout").session(registered.session)
                        .header("X-CSRF-Token", registered.csrf))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"注册测试\"}"))
                .andExpect(status().isUnauthorized());
        login("注册测试", "example-password");

        Login admin = adminLogin();
        mvc.perform(delete("/api/admin/students").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "注册测试"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("注册测试"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_registrations", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_passwords", Long.class)).isZero();
        mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"注册测试\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationCanBeClosedAndReopenedWithoutAffectingExistingStudents() throws Exception {
        jdbc.update("UPDATE app_settings SET registration_open = FALSE WHERE id = 1");

        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationOpen").value(false));
        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "关闭注册测试", "birthDate", "2008-05-20"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Registration is currently closed")));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_registrations", Long.class)).isZero();
        assertThat(studentService.authenticate("关闭注册测试")).isEmpty();
        assertThat(studentService.authenticate("张三")).isPresent();

        jdbc.update("UPDATE app_settings SET registration_open = TRUE WHERE id = 1");
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationOpen").value(true));
        register("注册恢复测试", "2008-05-20");
    }

    @Test
    void registrationRejectsNormalizedDuplicatesAndExistingRosterNames() throws Exception {
        register("Normalize Test", "2007-01-02");

        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "  ｎｏｒｍａｌｉｚｅ   ｔｅｓｔ ", "birthDate", "2007-01-02"))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "张三", "birthDate", "2007-01-02"))))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_registrations", Long.class)).isEqualTo(1);
    }

    @Test
    void registrationRejectsMissingInvalidAndFutureBirthDates() throws Exception {
        String future = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(1).toString();
        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "Future Date", "birthDate", future))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password", "name", "Missing Date"))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/student/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", "Old Date", "birthDate", "1899-12-31"))))
                .andExpect(status().isBadRequest());

        assertThat(studentService.authenticate("Future Date")).isEmpty();
        assertThat(studentService.authenticate("Missing Date")).isEmpty();
        assertThat(studentService.authenticate("Old Date")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_registrations", Long.class)).isZero();
    }

    @Test
    void adminAndStudentSessionsCoexistWithoutLoggingEachOtherOut() throws Exception {
        Login student = login("张三");
        MvcResult adminResult = mvc.perform(post("/api/auth/admin/login").session(student.session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "admin", "password", "test-password"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("admin"))
                .andReturn();
        MockHttpSession shared = (MockHttpSession) adminResult.getRequest().getSession(false);
        assertThat(shared.getAttribute("STUDENT_NAME")).isEqualTo("张三");
        assertThat(shared.getAttribute("ADMIN_NAME")).isEqualTo("admin");

        mvc.perform(get("/api/auth/session").session(shared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("student"))
                .andExpect(jsonPath("$.data.name").value("张三"));
        mvc.perform(get("/api/auth/admin/session").session(shared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("admin"));

        mvc.perform(post("/api/auth/admin/logout").session(shared)
                        .header("X-CSRF-Token", shared.getAttribute("CSRF_TOKEN").toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/session").session(shared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("student"));
        mvc.perform(get("/api/auth/admin/session").session(shared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("guest"));

        mvc.perform(post("/api/auth/admin/login").session(shared)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "admin", "password", "test-password"))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(shared)
                        .header("X-CSRF-Token", shared.getAttribute("CSRF_TOKEN").toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/session").session(shared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("admin"));
        mvc.perform(get("/api/auth/admin/session").session(shared))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("admin"));
    }

    @Test
    void onlyConfiguredSuperAdminCanChangeSkinWhileAllAdminsReceiveCurrentTheme() throws Exception {
        Login ordinary = adminLogin();
        mvc.perform(get("/api/auth/admin/session").session(ordinary.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("admin"))
                .andExpect(jsonPath("$.data.superAdmin").value(false));
        mvc.perform(get("/api/admin/settings").session(ordinary.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteSkin").value("LIGHT"));

        var requiredSettings = java.util.Map.of(
                "siteName", "校园服务", "siteDescription", "Campus services, all in one place.",
                "announcement", "Welcome", "rules", "Be kind",
                "registrationOpen", true, "requestsOpen", true, "votesOpen", true);
        var skinChange = new java.util.LinkedHashMap<String, Object>(requiredSettings);
        skinChange.put("siteSkin", "DARK");
        mvc.perform(patch("/api/admin/settings").session(ordinary.session)
                        .header("X-CSRF-Token", ordinary.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skinChange)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteSkin").value("LIGHT"));

        // 未修改皮肤的普通设置保存仍可继续，并保留当前主题。
        mvc.perform(patch("/api/admin/settings").session(ordinary.session)
                        .header("X-CSRF-Token", ordinary.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requiredSettings)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteSkin").value("LIGHT"));

        Login superAdmin = adminLogin("test-super-admin", "test-super-password");
        mvc.perform(get("/api/auth/admin/session").session(superAdmin.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.superAdmin").value(true));
        mvc.perform(patch("/api/admin/settings").session(superAdmin.session)
                        .header("X-CSRF-Token", superAdmin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skinChange)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteSkin").value("DARK"));
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteSkin").value("DARK"));
    }

    @Test
    void songModerationPermissionsAndWorkflowWork() throws Exception {
        Login student = login("张三");
        mvc.perform(get("/api/auth/session").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.songModerator").value(false));
        mvc.perform(get("/api/song-moderation/songs").session(student.session))
                .andExpect(status().isForbidden());

        Login admin = adminLogin();
        mvc.perform(patch("/api/admin/students/song-moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "张三", "enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.songModerator").value(true));
        mvc.perform(get("/api/auth/session").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.songModerator").value(true));

        submit(student, "独立审核歌曲", "审核歌手");
        MvcResult pending = mvc.perform(get("/api/song-moderation/songs").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].songName").value("独立审核歌曲"))
                .andReturn();
        long id = objectMapper.readTree(pending.getResponse().getContentAsString()).path("data").path(0).path("id").asLong();
        mvc.perform(patch("/api/song-moderation/songs/{id}/review", id).session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.reviewedBy").value("张三"));
        mvc.perform(get("/api/song-moderation/songs").param("filter", "pending").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].reviewedBy").value("张三"));
        mvc.perform(get("/api/songs").param("filter", "pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].songName").value("独立审核歌曲"));
        mvc.perform(patch("/api/song-moderation/songs/{id}/played", id).session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"played\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.played").value(true));
        mvc.perform(get("/api/songs").param("filter", "played"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].songName").value("独立审核歌曲"));

        // 批量通过与删除复用同一独立权限，并保持人数上限与 CSRF 校验。
        mvc.perform(patch("/api/admin/students/song-moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "李四", "enabled", true))))
                .andExpect(status().isOk());
        Login second = login("李四");
        submit(second, "批量审核歌曲", "批量歌手");
        long secondId = jdbc.queryForObject("SELECT MAX(id) FROM song_requests", Long.class);
        mvc.perform(post("/api/song-moderation/songs/bulk").session(second.session)
                        .header("X-CSRF-Token", second.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("action", "APPROVE", "ids", java.util.List.of(secondId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(1));
        mvc.perform(post("/api/song-moderation/songs/bulk").session(second.session)
                        .header("X-CSRF-Token", second.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("action", "DELETE", "ids", java.util.List.of(secondId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(1));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM song_requests WHERE id = ?", Integer.class, secondId)).isZero();

        mvc.perform(patch("/api/admin/students/song-moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "张三", "enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.songModerator").value(false));
        mvc.perform(get("/api/song-moderation/songs").session(student.session))
                .andExpect(status().isForbidden());

        mvc.perform(multipart("/api/admin/teachers/import").file(new MockMultipartFile("file", "teachers.txt", "text/plain",
                        "王老师".getBytes(StandardCharsets.UTF_8))).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk());
        MvcResult teacher = mvc.perform(post("/api/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "王老师", "password", "test-teacher-password"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.songModerator").value(true))
                .andReturn();
        mvc.perform(get("/api/song-moderation/songs").session((MockHttpSession) teacher.getRequest().getSession(false)))
                .andExpect(status().isOk());
    }

    @Test
    void productionConfigurationRequiresPrivatePasswords() throws Exception {
        String configuration = Files.readString(Path.of("src/main/resources/application.yml"), StandardCharsets.UTF_8);
        assertThat(configuration).contains("admin-username: ${CAMPUS_ADMIN_USERNAME:}", "admin-password: ${CAMPUS_ADMIN_PASSWORD:}",
                "password: ${CAMPUS_TEACHER_PASSWORD:}")
                .doesNotContain("admin-password: ${CAMPUS_ADMIN_PASSWORD:admin123}");
        String preview = Files.readString(Path.of("scripts/dev.mjs"), StandardCharsets.UTF_8);
        assertThat(preview).contains("仅本地预览", "local-teacher-password", "CAMPUS_ADMIN_USERNAME")
                .doesNotContain("CAMPUS_SUPER_ADMIN_USERNAME", "CAMPUS_FORUM_PIN_OPERATORS", "CAMPUS_VOLUNTEER_MAINTAINERS");
    }

    @Test
void motionAssetsAndReleaseAreAvailableAcrossTheSite() throws Exception {
        for (String path : List.of("/index.html", "/gpa.html", "/admin.html")) {
            String html = mvc.perform(get(path)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).contains("motion.js?v=1.3.8");
            if (path.equals("/index.html")) {
                assertThat(html).contains("id=\"account-profile-button\"", "id=\"profile-dialog\"",
                        "id=\"profile-birth-date\"", "id=\"profile-signature\"",
                        "id=\"volunteer-publisher-layout\"", "id=\"volunteer-teacher-tips\"",
                        "id=\"volunteer-student-guide\"", "id=\"volunteer-student-login\"",
                        "id=\"song-moderation-dialog\"", "id=\"song-moderation-link\"",
                        "id=\"song-moderation-policy-form\"", "id=\"song-review-required\"",
                        "id=\"semester-request-limit-input\"", "Reviewer <span class=\"label-zh\">审核员</span>",
                        "auth-switch-indicator segmented-indicator", "class=\"segmented-indicator\"",
                        "top-nav-indicator", "id=\"forum-closed\"", "论坛暂时关闭", "class=\"card forum-closed hidden\"")
                        .doesNotContain("id=\"volunteer-guest-prompt\"");
            }
            if (!path.equals("/admin.html")) {
                assertThat(html).contains("id=\"mobile-menu-toggle\"", "id=\"primary-navigation\"",
                        "aria-controls=\"primary-navigation\"", "navigation.js?v=1.3.8")
                        .doesNotContain("xiaxia-ink.js", "xiaxia-integration.js", "ink-nav-canvas");
            }
            if (path.equals("/gpa.html")) {
                assertThat(html).contains("href=\"/?view=volunteer\"");
            }
            if (path.equals("/admin.html")) {
                assertThat(html).contains("admin-bulk.js?v=1.3.8", "class=\"segmented-indicator\"",
                        "setting-forum-title", "setting-melody-subtitle", "setting-volunteer-title", "setting-gpa-subtitle",
                        "setting-site-skin", "class=\"skin-settings-card hidden\"", "data-skin-choice=\"DARK\"", "skin-choice-swatch-dark",
                        "teacher-password-form", "teacher-new-password", "teacher-confirm-password",
                        "setting-forum-open", "Show forum", "上架论坛",
                        "id=\"admin-password\"", "admin.js?v=1.3.8",
                        "skin.js?v=1.3.8", "data-skin=\"LIGHT\"",
                        "DARK", "CHRISTMAS", "SPRING_FESTIVAL", "SPRING_EQUINOX")
                        .doesNotContain("id=\"admin-panel-songs\"", "xiaxia-switch.js", "xiaxia-integration.css");
            }
        }
        String official = mvc.perform(get("/official.html")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(official).contains("校园服务", "Campus Services", "测试未结束，结束后主站将会出现在这里",
                        "official-welcome", "skin.js", "siteSkin", "campus-ui", "example.com")
                .doesNotContain("ICP备", "admin.html", "id=\"header-login-button\"");
        String css = mvc.perform(get("/styles.css")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(css).contains("--text-display: 32px", "--color-accent", "[hidden]",
                ".header-actions.mobile-open", ".mobile-menu-toggle", ".volunteer-student-guide-steps",
                ".segmented-indicator", ".teacher-checkbox", ".slogan-settings-grid",
                "data-skin=\"DARK\"", "data-skin=\"CHRISTMAS\"", "data-skin=\"SPRING_FESTIVAL\"", "data-skin=\"SPRING_EQUINOX\"",
                ".auth-dialog", ".update-toast", ".cookie-banner", ".header-profile", ".music-player",
                ".song-policy-card", ".song-policy-controls", ".reviewer-cell")
                .doesNotContain("gradient(", "backdrop-filter", "motion-ripple");
        String skin = mvc.perform(get("/skin.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(skin).contains("window.CampusSkin", "dataset.skin", "DARK", "CHRISTMAS", "SPRING_FESTIVAL",
                "SPRING_EQUINOX", "skins.includes(requested)").doesNotContain("requestAnimationFrame", "skin-canvas");
        String adminScript = mvc.perform(get("/admin.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(adminScript).contains("session.superAdmin", "CampusSkin?.apply", "skin-settings-card", "/api/settings/public", "song-moderator",
                "password: $(\"#admin-password\").value");
        String gpaScript = mvc.perform(get("/gpa.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(gpaScript).contains("initializeAssessmentDrag", "pointerdown", "ArrowUp", "markDirty",
                "applySlogans", "gpaTitle", "gpaSubtitle");
        String gpaCss = mvc.perform(get("/gpa.css")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(gpaCss).contains("assessment-drag-handle", "drag-over-top", "touch-action: none");
        String navigation = mvc.perform(get("/navigation.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(navigation).contains("mobile-open", "Escape", "aria-expanded");
        mvc.perform(get("/motion.js")).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
                        org.hamcrest.Matchers.containsString("prefers-reduced-motion")));
        mvc.perform(get("/styles.css")).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
                        org.hamcrest.Matchers.containsString(".switch-card input:checked::after")));
        String app = mvc.perform(get("/app.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(app).contains("$(\"#teacher-tab\").addEventListener(\"click\", () => switchAuthPanel(\"teacher\"))",
                "forum-pin-action", "canPinForum", "canMaintainAnyVolunteerTask", "moveAuthIndicator",
                "Share ideas, build community!", "applyServiceSlogans", "window.CampusGpa?.applySlogans",
                "updateForumAvailability", "forumOpen",
                "/api/song-moderation/songs", "songModerator", "updateSongModeratorAccess",
                "/api/song-moderation/policy", "Preview / 试听", "reviewer-cell", "semesterSubmissionCount")
                .contains("campus-services:seen-updates");
        mvc.perform(get("/api/updates/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value("1.3.8"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].titleEn").value("Accounts and forum"))
                .andExpect(jsonPath("$.data.items[0].titleZh").value("账号与论坛"))
                .andExpect(jsonPath("$.data.items[0].descriptionZh").value("完善了登录和注册，优化了论坛的显示界面"));
    }

    @Test
void homeIsTheDefaultServiceAndNewDesignIsConnectedAcrossTheSite() throws Exception {
        String home = mvc.perform(get("/index.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String admin = mvc.perform(get("/admin.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String gpa = mvc.perform(get("/gpa.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String app = Files.readString(Path.of("src/main/resources/static/app.js"), StandardCharsets.UTF_8);
        String welcome = Files.readString(Path.of("src/main/resources/static/welcome.js"), StandardCharsets.UTF_8);
        String design = Files.readString(Path.of("src/main/resources/static/design.css"), StandardCharsets.UTF_8);
        assertThat(home).contains("id=\"home-view\"", "id=\"home-nav\"", "id=\"home-services\"", "design.css",
                "app.js?v=1.3.8&amp;r=campus-ui", "welcome.js?v=1.3.8&amp;r=campus-ui");
        assertThat(home).contains("id=\"forum-view\" class=\"forum-view hidden\"");
        assertThat(home).contains("home-overview", "home-counts", "campus-drawing").doesNotContain("background.js");
        assertThat(admin).contains("design.css", "setting-melody-open", "setting-volunteer-open", "setting-cafeteria-open", "setting-gpa-open",
                "campus-ui");
        assertThat(gpa).contains("design.css", "campus-ui");
        assertThat(app).contains("activeService: \"home\"", "[\"home\", \"forum\", \"melody\", \"volunteer\", \"cafeteria\", \"gpa\"]",
                "window.CampusHome?.activate()", "window.CampusHome?.updateAccess()", "SERVICE_VISIBILITY_FIELDS", "applyServiceVisibility", "isServiceOpen");
        assertThat(Files.readString(Path.of("src/main/resources/static/skin.js"), StandardCharsets.UTF_8))
                .contains("window.CampusSkin", "dataset.skin");
        assertThat(welcome).contains("/api/cafeteria/menu?date=", "data-home-service", "isServiceOpen(\"cafeteria\")",
                "menu?.menuDate === today", "output.parentElement.hidden = !valid", "if (!item) return");
        assertThat(design).contains(".home-hero", ".home-service-row", "@media (max-width: 640px)",
                "@media (prefers-reduced-motion: reduce)", ":focus-visible", "campus.svg").doesNotContain("gradient(");
        mvc.perform(get("/campus.svg")).andExpect(status().isOk());
    }

    @Test
void everyPageUsesUnifiedCampusServiceIdentityAndNavigation() throws Exception {
        for (String path : List.of("/index.html", "/gpa.html", "/admin.html")) {
            List<String> navigationLabels = switch (path) {
                case "/index.html", "/gpa.html" -> List.of("Home", "Forum", "Melody", "Volunteer", "Cafeteria", "GPA", "Updates");
                default -> List.of();
            };
            String html = mvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-cache, must-revalidate"))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).contains("校园服务", "Campus Services",
                            "<footer class=\"site-footer\">", "1.3.8")
                    .doesNotContain("ICP备");

            if (path.equals("/admin.html")) {
                assertThat(html).contains("class=\"brand admin-brand\"", "id=\"admin-password\"")
                        .doesNotContain("<nav class=\"header-actions\"", "class=\"brand\" href=\"/\"");
                continue;
            }
            int navigationStart = html.indexOf("<nav class=\"header-actions\"");
            int navigationEnd = html.indexOf("</nav>", navigationStart);
            assertThat(navigationStart).isNotNegative();
            assertThat(navigationEnd).isGreaterThan(navigationStart);
            String navigation = html.substring(navigationStart, navigationEnd);
            int previousPosition = -1;
            for (String label : navigationLabels) {
                int position = navigation.indexOf(label);
                assertThat(position).as("%s navigation contains %s", path, label).isNotNegative();
                assertThat(position).as("%s navigation order at %s", path, label).isGreaterThan(previousPosition);
                previousPosition = position;
            }
            if (!path.equals("/index.html")) {
                assertThat(navigation).contains("href=\"/?view=forum\"", "href=\"/?view=melody\"");
            }
        }

        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache, must-revalidate"));

        String home = mvc.perform(get("/index.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(home).contains("id=\"home-title\"", "id=\"home-services\"", "校园服务", "id=\"service-title\"", "校园论坛",
                                                "id=\"forum-view\"", "id=\"post-form\"", "id=\"melody-view\"", "id=\"updates-dialog\"", "id=\"update-toast\"", "版本更新",
                        "id=\"forum-moderation-link\"", "id=\"moderation-dialog\"", "id=\"moderation-list\"",
                        "你的投稿已通过，静候佳音", "1.3.8", "admin@example.com")
                .doesNotContain("Your song.", "Your story.", "Share a melody.", "ICP备");
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteVersion").value("1.3.8"));
    }

@Test
    void dialogPolishHidesNativeScrollbarAndKeepsCloseAccessible() throws Exception {
        String design = mvc.perform(get("/design.css")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(design).contains("scrollbar-width: none", "overscroll-behavior: contain", "position: sticky",
                        "box-shadow: 0 0 0 4px var(--color-surface)", "padding-right: 56px", ".student-table.song-table th:nth-child(5)").doesNotContain("gradient(", "backdrop-filter");
        for (String path : List.of("/index.html", "/gpa.html")) {
            String html = mvc.perform(get(path)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).contains("design.css?v=1.3.8&amp;r=campus-ui-5", "<svg viewBox=\"0 0 24 24\" aria-hidden=\"true\"><path d=\"M6 6l12 12M18 6L6 18\"/></svg>");
            assertThat(java.util.regex.Pattern.compile("<button[^>]*class=\"dialog-close\"[^>]*>[^<]</button>").matcher(html).find()).isFalse();
        }
        for (String path : List.of("/admin.html", "/official.html")) {
            String html = mvc.perform(get(path)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).contains("design.css?v=1.3.8&amp;r=campus-ui-5");
        }
        String appScript = mvc.perform(get("/app.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(appScript).contains("date.textContent = release.releaseDate;", "dialog.scrollTop = 0;")
                .doesNotContain("new Intl.DateTimeFormat(\"en-GB\", { day: \"numeric\", month: \"long\", year: \"numeric\" })");
    }

    @Test
    void studentCanReadAndEditPrivateProfileWithCalculatedAge() throws Exception {
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        Login login = login("张三");
        mvc.perform(get("/api/profile").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.age").doesNotExist())
                .andExpect(jsonPath("$.data.birthDate").doesNotExist())
                .andExpect(jsonPath("$.data.signature").value(""));
        mvc.perform(patch("/api/profile").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "birthDate", "2007-01-02", "signature", "  Campus music  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.age").value(java.time.Period.between(java.time.LocalDate.parse("2007-01-02"), java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"))).getYears()))
                .andExpect(jsonPath("$.data.birthDate").value("2007-01-02"))
                .andExpect(jsonPath("$.data.signature").value("Campus music"));
        mvc.perform(get("/api/profile").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signature").value("Campus music"));
        mvc.perform(patch("/api/profile").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "birthDate", "2099-01-01", "signature", "Invalid"))))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/profile").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "signature", "x".repeat(161)))))
                .andExpect(status().isBadRequest());

        Login registered = register("年龄测试", "2008-02-03");
        mvc.perform(get("/api/profile").session(registered.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.age").value(java.time.Period.between(java.time.LocalDate.parse("2008-02-03"), java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"))).getYears()))
                .andExpect(jsonPath("$.data.birthDate").value("2008-02-03"));
    }

    @Test
    void gpaCalculationIsPublicButSavedCoursesRequireStudentLogin() throws Exception {
        MvcResult guestResult = mvc.perform(get("/api/auth/session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("guest"))
                .andReturn();
        MockHttpSession guest = (MockHttpSession) guestResult.getRequest().getSession(false);
        String guestCsrf = guest.getAttribute(AuthSupport.CSRF_TOKEN).toString();

        mvc.perform(post("/api/gpa/calculate").session(guest)
                        .header("X-CSRF-Token", guestCsrf)
                        .contentType(MediaType.APPLICATION_JSON).content(GPA_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subject").value("Mathematics"))
                .andExpect(jsonPath("$.data.currentGrade").value(87.0))
                .andExpect(jsonPath("$.data.completedWeight").value(30.0))
                .andExpect(jsonPath("$.data.remainingWeight").value(70.0))
                .andExpect(jsonPath("$.data.maximumPossible").value(96.1))
                .andExpect(jsonPath("$.data.requiredRemainingAverage").value(77.0))
                .andExpect(jsonPath("$.data.targetStatus").value("ON_TRACK"));

        mvc.perform(get("/api/gpa/courses").session(guest))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentCanSaveListLoadAndDeleteGpaCourse() throws Exception {
        Login login = login("张三");
        mvc.perform(put("/api/gpa/course").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON).content(GPA_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.savedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.calculation.subject").value("Mathematics"));

        mvc.perform(get("/api/gpa/courses").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].subject").value("Mathematics"));
        mvc.perform(get("/api/gpa/course").param("subject", "mathematics").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assessments.length()").value(3))
                .andExpect(jsonPath("$.data.assessments[2].score").doesNotExist())
                .andExpect(jsonPath("$.data.calculation.currentGrade").value(87.0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gpa_assessments", Long.class)).isEqualTo(3);

        // 拖拽后按当前列表顺序重写 item_order，重新读取时保持新顺序。
        com.fasterxml.jackson.databind.node.ObjectNode reordered = (com.fasterxml.jackson.databind.node.ObjectNode) objectMapper.readTree(GPA_REQUEST);
        com.fasterxml.jackson.databind.node.ArrayNode items = (com.fasterxml.jackson.databind.node.ArrayNode) reordered.path("assessments");
        JsonNode first = items.get(0);
        items.set(0, items.get(1));
        items.set(1, first);
        mvc.perform(put("/api/gpa/course").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON).content(reordered.toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/gpa/course").param("subject", "mathematics").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assessments[0].name").value("Assignment 1"))
                .andExpect(jsonPath("$.data.assessments[1].name").value("Quiz 1"));

        mvc.perform(delete("/api/gpa/course").param("subject", "Mathematics").session(login.session)
                        .header("X-CSRF-Token", login.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true));
        mvc.perform(get("/api/gpa/courses").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void oneStudentCanSubmitOnlyOnceEvenAfterLogoutAndLogin() throws Exception {
        Login login = login("张三");
        long id = submit(login, "晴天", "周杰伦");
        assertThat(id).isPositive();
        mvc.perform(get("/api/songs").param("filter", "pending").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/api/auth/session").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submissionReviewStatus").value("PENDING"));
        review(id, "APPROVED");
        mvc.perform(get("/api/auth/session").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submissionReviewStatus").value("APPROVED"));
        mvc.perform(get("/api/songs").param("filter", "pending").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].songName").value("晴天"))
                .andExpect(jsonPath("$.data[0].requesterName").value("张*"))
                .andExpect(jsonPath("$.data[0].reviewStatus").value("APPROVED"));
        mvc.perform(get("/api/songs").param("filter", "played").session(login.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        submitExpectingConflict(login, "七里香", "周杰伦");

        mvc.perform(post("/api/auth/logout").session(login.session)
                        .header("X-CSRF-Token", login.csrf))
                .andExpect(status().isOk());
        Login again = login("张三");
        submitExpectingConflict(again, "稻香", "周杰伦");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM song_requests", Long.class)).isEqualTo(1);
    }

    @Test
    void studentCanToggleOneVotePerSong() throws Exception {
        Login requester = login("张三");
        long songId = submit(requester, "夜空中最亮的星", "逃跑计划");
        review(songId, "APPROVED");
        Login voter = login("李四");

        mvc.perform(post("/api/songs/{id}/vote", songId).session(voter.session)
                        .header("X-CSRF-Token", voter.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.voted").value(true))
                .andExpect(jsonPath("$.data.votes").value(1));
        mvc.perform(post("/api/songs/{id}/vote", songId).session(voter.session)
                        .header("X-CSRF-Token", voter.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.voted").value(false))
                .andExpect(jsonPath("$.data.votes").value(0));
    }

    @Test
    void forumSupportsPersistentPostsLikesCommentsAndReposts() throws Exception {
        mvc.perform(get("/api/forum/posts"))
                .andExpect(status().isOk());

        Login author = login("张三");
        MvcResult created = mvc.perform(multipart("/api/forum/posts").param("content", "Welcome to the Campus Forum! <b>Plain text</b>")
                        .session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authorName").value("张三"))
                .andExpect(jsonPath("$.data.content").value("Welcome to the Campus Forum! <b>Plain text</b>"))
                .andExpect(jsonPath("$.data.likes").value(0))
                .andReturn();
        long postId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        Login classmate = login("李四");
        mvc.perform(post("/api/forum/posts/{id}/like", postId).session(classmate.session)
                        .header("X-CSRF-Token", classmate.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.likes").value(1));
        mvc.perform(post("/api/forum/posts/{id}/comments", postId).session(classmate.session)
                        .header("X-CSRF-Token", classmate.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("content", "Great to see you here!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authorName").value("李四"));
        mvc.perform(get("/api/forum/posts/{id}/comments", postId).session(author.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].content").value("Great to see you here!"));
        mvc.perform(post("/api/forum/posts/{id}/repost", postId).session(classmate.session)
                        .header("X-CSRF-Token", classmate.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("content", "Sharing with my class"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalPost.id").value(postId))
                .andExpect(jsonPath("$.data.originalPost.authorName").value("张三"));

        mvc.perform(get("/api/forum/posts").session(author.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].content").value("Sharing with my class"))
                .andExpect(jsonPath("$.data[0].originalPost.content")
                        .value("Welcome to the Campus Forum! <b>Plain text</b>"))
                .andExpect(jsonPath("$.data[1].likes").value(1))
                .andExpect(jsonPath("$.data[1].comments").value(1))
                .andExpect(jsonPath("$.data[1].reposts").value(1))
                .andExpect(jsonPath("$.data[1].likedByMe").value(false));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM forum_posts", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM forum_post_likes", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM forum_comments", Long.class)).isEqualTo(1);
    }

    @Test
    void onlyDesignatedOperatorsCanPinAnyPostAndPinnedPostsAppearFirst() throws Exception {
        Login author = login("张三");
        long firstPost = objectMapper.readTree(mvc.perform(multipart("/api/forum/posts")
                        .param("content", "第一篇普通帖子").session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();
        long secondPost = objectMapper.readTree(mvc.perform(multipart("/api/forum/posts")
                        .param("content", "第二篇普通帖子").session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();

        Login ordinary = login("李四");
        mvc.perform(patch("/api/forum/posts/{id}/pin", firstPost).session(ordinary.session)
                        .header("X-CSRF-Token", ordinary.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":true}"))
                .andExpect(status().isForbidden());

        Login admin = adminLogin();
        for (String name : java.util.List.of("Operator One", "test-super-admin", "Operator Three")) {
            mvc.perform(post("/api/admin/students").session(admin.session)
                            .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(java.util.Map.of("name", name))))
                    .andExpect(status().isOk());
        }
        Login firstOperator = login("Operator One");
        mvc.perform(get("/api/auth/session").session(firstOperator.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canPinForum").value(true))
                .andExpect(jsonPath("$.data.canMaintainAnyVolunteerTask").value(true));
        mvc.perform(patch("/api/forum/posts/{id}/pin", firstPost).session(firstOperator.session)
                        .header("X-CSRF-Token", firstOperator.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pinned").value(true))
                .andExpect(jsonPath("$.data.pinnedAt").isNotEmpty());
        Login secondOperator = login("test-super-admin");
        mvc.perform(patch("/api/forum/posts/{id}/pin", secondPost).session(secondOperator.session)
                        .header("X-CSRF-Token", secondOperator.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pinned").value(true));
        Login thirdOperator = login("Operator Three");
        mvc.perform(patch("/api/forum/posts/{id}/pin", firstPost).session(thirdOperator.session)
                        .header("X-CSRF-Token", thirdOperator.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pinned").value(false));

        mvc.perform(get("/api/forum/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(secondPost))
                .andExpect(jsonPath("$.data[0].pinned").value(true))
                .andExpect(jsonPath("$.data[1].id").value(firstPost))
                .andExpect(jsonPath("$.data[1].pinned").value(false));
    }

    @Test
    void uncertainForumPostRequiresStudentModeratorApprovalBeforePublication() throws Exception {
        when(forumAiModerator.moderate(anyString())).thenReturn(new ForumAiModerator.Decision(
                ForumAiModerator.DecisionType.REVIEW, "Needs human context / 需要人工判断", 0.42, "deepseek-flash"));
        Login author = login("张三");
        MvcResult created = mvc.perform(multipart("/api/forum/posts").param("content", "A post needing context")
                        .session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.data.moderationReason").value("Needs human context / 需要人工判断"))
                .andReturn();
        long postId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mvc.perform(get("/api/forum/posts").session(author.session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());

        Login moderator = login("李四");
        mvc.perform(get("/api/forum/moderation/queue").session(moderator.session))
                .andExpect(status().isForbidden());
        Login admin = adminLogin();
        mvc.perform(patch("/api/admin/students/moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "李四", "enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumModerator").value(true));
        mvc.perform(get("/api/admin/students").session(admin.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[1].name").value("李四"))
                .andExpect(jsonPath("$.data[1].forumModerator").value(true));
        mvc.perform(get("/api/auth/session").session(moderator.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumModerator").value(true));
        mvc.perform(get("/api/forum/moderation/queue").session(moderator.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(postId));

        mvc.perform(patch("/api/forum/moderation/posts/{id}", postId).session(moderator.session)
                        .header("X-CSRF-Token", moderator.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "decision", "APPROVED", "reason", "Safe after reading context / 结合语境确认安全"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.moderatedBy").value("李四"));
        mvc.perform(get("/api/forum/posts").session(author.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].moderationStatus").value("APPROVED"));

        mvc.perform(delete("/api/forum/moderation/posts/{id}", postId).session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/forum/moderation/posts/{id}", postId).session(moderator.session)
                        .header("X-CSRF-Token", moderator.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true));
        mvc.perform(get("/api/forum/posts").session(author.session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());

        mvc.perform(patch("/api/admin/students/moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "李四", "enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumModerator").value(false));
        mvc.perform(get("/api/forum/moderation/queue").session(moderator.session))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectedForumPostNeverBecomesPublicOrInteractive() throws Exception {
        when(forumAiModerator.moderate(anyString())).thenReturn(new ForumAiModerator.Decision(
                ForumAiModerator.DecisionType.REJECT, "Clear rule violation / 明确违反规则", 0.98, "deepseek-flash"));
        Login author = login("张三");
        MvcResult created = mvc.perform(multipart("/api/forum/posts").param("content", "Rejected test post")
                        .session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("REJECTED"))
                .andReturn();
        long postId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mvc.perform(get("/api/forum/posts").session(author.session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(post("/api/forum/posts/{id}/like", postId).session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isNotFound());
    }

    @Test
    void forumValidatesContentAndRejectsUnknownPosts() throws Exception {
        Login login = login("张三");
        mvc.perform(multipart("/api/forum/posts").param("content", "  ").session(login.session)
                        .header("X-CSRF-Token", login.csrf))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/forum/posts/{id}/comments", 999999).session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Hello\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/forum/posts/{id}/like", 999999).session(login.session)
                        .header("X-CSRF-Token", login.csrf))
                .andExpect(status().isNotFound());
        mvc.perform(multipart("/api/forum/posts").param("content", "No CSRF").session(login.session))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM forum_posts", Long.class)).isZero();
    }

    @Test
    void pendingAndRejectedSongsStayPrivateUntilApproved() throws Exception {
        Login requester = login("张三");
        long songId = submit(requester, "审核测试歌曲", "测试歌手");
        mvc.perform(get("/api/songs").param("filter", "all").session(requester.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        Login voter = login("李四");
        mvc.perform(post("/api/songs/{id}/vote", songId).session(voter.session)
                        .header("X-CSRF-Token", voter.csrf))
                .andExpect(status().isBadRequest());

        review(songId, "REJECTED");
        mvc.perform(get("/api/songs").param("filter", "all").session(requester.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        Login admin = adminLogin();
        mvc.perform(get("/api/admin/songs").param("filter", "rejected").session(admin.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].requesterName").value("张三"))
                .andExpect(jsonPath("$.data[0].reviewStatus").value("REJECTED"));

        review(songId, "APPROVED");
        mvc.perform(get("/api/songs").param("filter", "pending").session(requester.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].songName").value("审核测试歌曲"));
    }

    @Test
    void studentCannotAccessAdminApisAndMutationsRequireCsrf() throws Exception {
        Login login = login("张三");
        mvc.perform(get("/api/admin/songs").session(login.session))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/songs").session(login.session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"songName\":\"晴天\",\"artist\":\"周杰伦\",\"message\":\"\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanBulkReviewSongsAndManageStudents() throws Exception {
        Login first = login("张三");
        Login second = login("李四");
        long firstSong = submit(first, "批量歌曲一", "歌手一");
        long secondSong = submit(second, "批量歌曲二", "歌手二");
        Login admin = adminLogin();
        mvc.perform(post("/api/admin/songs/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "APPROVE", "ids", java.util.List.of(firstSong, secondSong)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(2));
        mvc.perform(post("/api/admin/songs/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "REJECT", "ids", java.util.List.of(firstSong)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(1));
        mvc.perform(post("/api/admin/songs/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "DELETE", "ids", java.util.List.of(firstSong)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(1));

        mvc.perform(post("/api/admin/students/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "FORUM_GRANT", "names", java.util.List.of("张三", "李四")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(2));
        mvc.perform(get("/api/auth/session").session(first.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumModerator").value(true));
        mvc.perform(post("/api/admin/students/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "VIDEO_GRANT", "names", java.util.List.of("张三", "李四")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(2));
        mvc.perform(get("/api/auth/session").session(second.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.videoUploader").value(true));
        mvc.perform(post("/api/admin/students/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "DELETE", "names", java.util.List.of("张三", "李四")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(2))
                .andExpect(jsonPath("$.data.studentCount").value(4));
        assertThat(studentService.authenticate("张三")).isEmpty();
        assertThat(studentService.authenticate("李四")).isEmpty();

        mvc.perform(post("/api/admin/students/bulk").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "DELETE", "names", java.util.List.of("王五", "赵六", "陈晨", "林晓")))))
                .andExpect(status().isBadRequest());
        assertThat(studentService.count()).isEqualTo(4);
    }

    @Test
    void adminTxtBatchImportSkipsDuplicates() throws Exception {
        Login admin = adminLogin();
        MockMultipartFile file = new MockMultipartFile("file", "students.txt", "text/plain",
                "\uFEFF张三\n张三\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/admin/students/batch").file(file).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.addedCount").value(0))
                .andExpect(jsonPath("$.data.duplicateCount").value(2))
                .andExpect(jsonPath("$.data.studentCount").isNumber());
    }

    @Test
    void newerStudentLoginInvalidatesOnlyTheSameAccount() throws Exception {
        Login first = login("张三");
        Login otherStudent = login("李四");
        Login latest = login("张三");

        assertThat(first.session.isInvalid()).isTrue();
        assertThat(otherStudent.session.isInvalid()).isFalse();
        assertThat(latest.session.isInvalid()).isFalse();
    }

    @Test
    void newerAdminLoginInvalidatesPreviousAdminSession() throws Exception {
        Login first = adminLogin();
        Login latest = adminLogin();

        assertThat(first.session.isInvalid()).isTrue();
        assertThat(latest.session.isInvalid()).isFalse();
    }

    @Test
    void adminCanUpdateWebsiteNameAndIntroduction() throws Exception {
        Login admin = adminLogin();
        var payload = java.util.Map.of(
                "siteName", "校园服务",
                "siteDescription", "Share your melody.\n让校园听见你的心意。",
                "announcement", "Station announcement / 广播站公告",
                "rules", "One song per student. / 每位学生一首歌曲。",
                "registrationOpen", false,
                "requestsOpen", true,
                "votesOpen", true);

        mvc.perform(patch("/api/admin/settings").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("校园服务"))
                .andExpect(jsonPath("$.data.siteDescription").value("Share your melody.\n让校园听见你的心意。"))
                .andExpect(jsonPath("$.data.registrationOpen").value(false));

        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("校园服务"))
                .andExpect(jsonPath("$.data.siteDescription").value("Share your melody.\n让校园听见你的心意。"))
                .andExpect(jsonPath("$.data.announcement").value("Station announcement / 广播站公告"))
                .andExpect(jsonPath("$.data.registrationOpen").value(false));
    }

    @Test
    void concurrentSubmissionsCannotBypassSemesterQuota() throws Exception {
        int threads = 12;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    try {
                        songService.submit("same-student-hash", "张三", "同一学生并发点歌", "歌手", "测试", null);
                        return "created";
                    } catch (BusinessException ex) {
                        return ex.getMessage();
                    }
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            long created = 0;
            long conflicts = 0;
            for (Future<String> result : results) {
                String value = result.get(15, TimeUnit.SECONDS);
                if (value.equals("created")) created++;
                if (value.contains("仅可点歌一次")) conflicts++;
            }
            assertThat(created).isEqualTo(1);
            assertThat(conflicts).isEqualTo(threads - 1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM song_requests", Long.class)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void songPolicyCanDisableReviewAndApplySemesterQuota() throws Exception {
        Login student = login("张三");
        Login admin = adminLogin();
        mvc.perform(patch("/api/admin/students/song-moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "张三", "enabled", true))))
                .andExpect(status().isOk());
        Login ordinary = login("李四");
        submit(student, "待审核旧歌", "审核歌手");
        mvc.perform(get("/api/auth/session").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.semesterSubmissionCount").value(1))
                .andExpect(jsonPath("$.data.semesterRequestLimit").value(1));

        mvc.perform(patch("/api/song-moderation/policy").session(ordinary.session)
                        .header("X-CSRF-Token", ordinary.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "reviewRequired", false, "semesterRequestLimit", 2))))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/song-moderation/policy").session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "reviewRequired", false, "semesterRequestLimit", 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewRequired").value(false))
                .andExpect(jsonPath("$.data.semesterRequestLimit").value(2))
                .andExpect(jsonPath("$.data.autoApprovedCount").value(1))
                .andExpect(jsonPath("$.data.semesterKey").isNotEmpty());
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.songReviewRequired").value(false))
                .andExpect(jsonPath("$.data.semesterRequestLimit").value(2));
        mvc.perform(get("/api/song-moderation/songs").param("filter", "all").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data[0].reviewedBy").value("免审核自动通过"));

        long secondId = submit(student, "免审核新歌", "审核歌手");
        assertThat(jdbc.queryForObject("SELECT review_status FROM song_requests WHERE id = ?", String.class, secondId))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("SELECT reviewed_by FROM song_requests WHERE id = ?", String.class, secondId))
                .isEqualTo("免审核自动通过");
        mvc.perform(post("/api/songs").session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "songName", "超过学期额度", "artist", "审核歌手", "message", "第三首"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("本学期已提交 2 首歌曲，每人每学期最多可点 2 首"));

        mvc.perform(patch("/api/song-moderation/policy").session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "reviewRequired", true, "semesterRequestLimit", 1000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewRequired").value(true))
                .andExpect(jsonPath("$.data.semesterRequestLimit").value(1000));
        long thirdId = submit(student, "恢复审核歌曲", "审核歌手");
        assertThat(jdbc.queryForObject("SELECT review_status FROM song_requests WHERE id = ?", String.class, thirdId))
                .isEqualTo("PENDING");
        for (int invalid : new int[]{0, 1001}) {
            mvc.perform(patch("/api/song-moderation/policy").session(student.session)
                            .header("X-CSRF-Token", student.csrf)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(java.util.Map.of("semesterRequestLimit", invalid))))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void legacySingleSubmissionConstraintIsMigratedWithoutDataLoss() {
        jdbc.execute("ALTER TABLE song_requests ADD CONSTRAINT legacy_student_unique UNIQUE(student_hash)");
        new SongSchemaMigration(jdbc).afterPropertiesSet();
        songRepository.insert("legacy-student", "旧库学生", "旧库歌曲一", "歌手", "", null, null, null);
        songRepository.insert("legacy-student", "旧库学生", "旧库歌曲二", "歌手", "", null, null, null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM song_requests WHERE student_hash = 'legacy-student'", Integer.class))
                .isEqualTo(2);
        List<String> remaining = jdbc.queryForList("""
                SELECT constraint_name FROM information_schema.table_constraints
                WHERE LOWER(constraint_schema) = 'public' AND LOWER(table_name) = 'song_requests'
                  AND constraint_type = 'UNIQUE'
                """, String.class);
        assertThat(remaining).isEmpty();
    }

    @Test
    void previousSemesterRequestsDoNotConsumeCurrentQuota() throws Exception {
        Login student = login("张三");
        long oldId = submit(student, "旧学期歌曲", "审核歌手");
        jdbc.update("UPDATE song_requests SET created_at = '2020-01-01 00:00:00' WHERE id = ?", oldId);
        submit(student, "当前学期歌曲", "审核歌手");
        mvc.perform(get("/api/auth/session").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.semesterSubmissionCount").value(1))
                .andExpect(jsonPath("$.data.hasSubmitted").value(true));
        submitExpectingConflict(student, "当前学期超额歌曲", "审核歌手");
    }

    @Test
    void adminCanAddAndBatchDeleteTeachers() throws Exception {
        Login admin = adminLogin();
        mvc.perform(post("/api/admin/teachers").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "陈老师"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("陈老师"));
        mvc.perform(post("/api/admin/teachers").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "陈老师"))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/teachers").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "李老师"))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/admin/teachers/batch").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "DELETE", "names", java.util.List.of("陈老师", "李老师")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(2));
        mvc.perform(get("/api/admin/teachers").session(admin.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(post("/api/admin/teachers/batch").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "action", "DELETE", "names", java.util.List.of()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void teacherImportLoginAndVolunteerTaskFlowWorks() throws Exception {
        Login admin = adminLogin();
        MockMultipartFile file = new MockMultipartFile("file", "teachers.txt", "text/plain",
                "王老师\n李老师\n王老师".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/teachers/import").file(file).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.addedCount").value(2))
                .andExpect(jsonPath("$.data.duplicateCount").value(1));

        mvc.perform(post("/api/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "王老师", "password", "test-teacher-password"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("teacher"))
                .andExpect(jsonPath("$.data.forumModerator").value(true))
                .andExpect(jsonPath("$.data.videoUploader").value(true))
                .andExpect(jsonPath("$.data.canVolunteer").value(true));
        MvcResult loginResult = mvc.perform(post("/api/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "王老师", "password", "test-teacher-password"))))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession teacher = (MockHttpSession) loginResult.getRequest().getSession(false);
        mvc.perform(get("/api/forum/moderation/queue").session(teacher))
                .andExpect(status().isOk());

        MvcResult created = mvc.perform(post("/api/volunteer/tasks").session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "校园环境维护", "description", "整理校园公共区域",
                                "serviceDate", "2099-12-31", "durationHours", 2.5, "reward", "CUSTOM", "customReward", "校园纪念品", "capacity", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("校园环境维护"))
                .andExpect(jsonPath("$.data.serviceDate").value("2099-12-31"))
                .andExpect(jsonPath("$.data.reward").value("校园纪念品"))
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mvc.perform(get("/api/volunteer/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("校园环境维护"));
        mvc.perform(delete("/api/volunteer/tasks/{id}", id).session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true));
    }

    @Test
    void studentVolunteerAuthorizationAndGraduationHoursWork() throws Exception {
        Login student = login("张三");
        mvc.perform(post("/api/volunteer/tasks").session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "学生志愿项目", "serviceDate", "2099-12-31",
                                "durationHours", 1, "reward", "CUSTOM", "capacity", 1))))
                .andExpect(status().isForbidden());
        Login admin = adminLogin();
        mvc.perform(patch("/api/admin/students/volunteer").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "张三", "enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.volunteer").value(true));

        MvcResult created = mvc.perform(post("/api/volunteer/tasks").session(student.session)
                        .header("X-CSRF-Token", student.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "学生志愿项目", "description", "学生协助校园服务",
                                "serviceDate", "2099-12-31", "durationHours", 1.5, "reward", "CUSTOM", "customReward", "定制饮品", "capacity", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reward").value("定制饮品"))
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mvc.perform(delete("/api/volunteer/tasks/{id}", id).session(student.session)
                        .header("X-CSRF-Token", student.csrf))
                .andExpect(status().isOk());

        Login superAdmin = adminLogin("test-super-admin", "test-super-password");
        mvc.perform(patch("/api/admin/settings").session(superAdmin.session)
                        .header("X-CSRF-Token", superAdmin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.ofEntries(
                                java.util.Map.entry("siteName", "校园服务"), java.util.Map.entry("siteDescription", "Campus services, all in one place."),
                                java.util.Map.entry("announcement", "Welcome"), java.util.Map.entry("rules", "Be kind"),
                                java.util.Map.entry("registrationOpen", true), java.util.Map.entry("requestsOpen", true), java.util.Map.entry("votesOpen", true),
                                java.util.Map.entry("forumTitle", "Share ideas, build community!"), java.util.Map.entry("forumSubtitle", "分享想法，共建社区！"),
                                java.util.Map.entry("melodyTitle", "Melody custom title"), java.util.Map.entry("melodySubtitle", "点歌台自定义副标题"),
                                java.util.Map.entry("volunteerTitle", "Volunteer custom title"), java.util.Map.entry("volunteerSubtitle", "志愿自定义副标题"),
                                java.util.Map.entry("gpaTitle", "GPA custom title"), java.util.Map.entry("gpaSubtitle", "成绩自定义副标题"),
                                java.util.Map.entry("volunteerGraduationHours", 48.5),
                                java.util.Map.entry("siteSkin", "CHRISTMAS")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.volunteerGraduationHours").value(48.5))
                .andExpect(jsonPath("$.data.siteSkin").value("CHRISTMAS"));
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.volunteerGraduationHours").value(48.5))
                .andExpect(jsonPath("$.data.forumTitle").value("Share ideas, build community!"))
                .andExpect(jsonPath("$.data.forumSubtitle").value("分享想法，共建社区！"))
                .andExpect(jsonPath("$.data.melodyTitle").value("Melody custom title"))
                .andExpect(jsonPath("$.data.volunteerSubtitle").value("志愿自定义副标题"))
                .andExpect(jsonPath("$.data.gpaTitle").value("GPA custom title"))
                .andExpect(jsonPath("$.data.gpaSubtitle").value("成绩自定义副标题"))
                .andExpect(jsonPath("$.data.siteSkin").value("CHRISTMAS"));
    }

    @Test
    void onlyPublisherAndConfiguredMaintainerCanDeleteTasksAndManageTheirParticipants() throws Exception {
        Login admin = adminLogin();
        MockMultipartFile file = new MockMultipartFile("file", "teachers.txt", "text/plain", "王老师\n李老师".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/teachers/import").file(file).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk());
        MvcResult teacherLogin = mvc.perform(post("/api/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "王老师", "password", "test-teacher-password"))))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession teacher = (MockHttpSession) teacherLogin.getRequest().getSession(false);
        MvcResult created = mvc.perform(post("/api/volunteer/tasks").session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "教师维护项目", "description", "由教师创建",
                                "serviceDate", "2099-12-31", "durationHours", 2, "reward", "NONE", "capacity", 1))))
                .andExpect(status().isOk()).andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult otherTeacherLogin = mvc.perform(post("/api/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "李老师", "password", "test-teacher-password"))))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession otherTeacher = (MockHttpSession) otherTeacherLogin.getRequest().getSession(false);
        String otherTeacherCsrf = otherTeacher.getAttribute("CSRF_TOKEN").toString();
        mvc.perform(get("/api/volunteer/tasks/{id}/participants", id).session(otherTeacher))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/volunteer/tasks/{id}", id).session(otherTeacher)
                        .header("X-CSRF-Token", otherTeacherCsrf))
                .andExpect(status().isForbidden());

        Login other = login("李四");
        mvc.perform(patch("/api/admin/students/volunteer").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "李四", "enabled", true))))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/volunteer/tasks/{id}", id).session(other.session)
                        .header("X-CSRF-Token", other.csrf))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/admin/students").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "Operator One"))))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/admin/students/volunteer").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", "Operator One", "enabled", true))))
                .andExpect(status().isOk());
        Login developer = login("Operator One");
        mvc.perform(delete("/api/volunteer/tasks/{id}", id).session(developer.session)
                        .header("X-CSRF-Token", developer.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true));
    }

    @Test
    void signupCapacityWaitlistPromotionAndCancellationCooldownWork() throws Exception {
        Login admin = adminLogin();
        MockMultipartFile file = new MockMultipartFile("file", "teachers.txt", "text/plain", "王老师".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/teachers/import").file(file).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk());
        MvcResult teacherLogin = mvc.perform(post("/api/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "name", "王老师", "password", "test-teacher-password"))))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession teacher = (MockHttpSession) teacherLogin.getRequest().getSession(false);
        MvcResult created = mvc.perform(post("/api/volunteer/tasks").session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "限一人项目", "description", "测试候补", "serviceDate", "2099-12-31",
                                "durationHours", 1, "reward", "NONE", "capacity", 1))))
                .andExpect(status().isOk()).andReturn();
        long taskId = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();

        Login first = login("张三");
        mvc.perform(post("/api/volunteer/tasks/{id}/signup", taskId).session(first.session)
                        .header("X-CSRF-Token", first.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        mvc.perform(post("/api/volunteer/tasks/{id}/signup", taskId).session(first.session)
                        .header("X-CSRF-Token", first.csrf))
                .andExpect(status().isConflict());
        Login second = login("李四");
        mvc.perform(post("/api/volunteer/tasks/{id}/signup", taskId).session(second.session)
                        .header("X-CSRF-Token", second.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITLIST"))
                .andExpect(jsonPath("$.data.position").value(1));
        MvcResult participants = mvc.perform(get("/api/volunteer/tasks/{id}/participants", taskId).session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].studentName").value("张三"))
                .andExpect(jsonPath("$.data[1].studentName").value("李四"))
                .andExpect(jsonPath("$.data[1].status").value("WAITLIST"))
                .andReturn();
        long firstParticipation = objectMapper.readTree(participants.getResponse().getContentAsString())
                .path("data").path(0).path("id").asLong();
        mvc.perform(delete("/api/volunteer/participants/{id}", firstParticipation).session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/volunteer/tasks/{id}/participants", taskId).session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].studentName").value("李四"))
                .andExpect(jsonPath("$.data[0].status").value("CONFIRMED"));

        MvcResult secondTask = mvc.perform(post("/api/volunteer/tasks").session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "第二次取消", "serviceDate", "2099-12-31", "durationHours", 1,
                                "reward", "NONE", "capacity", 1))))
                .andExpect(status().isOk()).andReturn();
        long secondTaskId = objectMapper.readTree(secondTask.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mvc.perform(post("/api/volunteer/tasks/{id}/signup", secondTaskId).session(first.session)
                        .header("X-CSRF-Token", first.csrf))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/volunteer/tasks/{id}/signup", secondTaskId).session(first.session)
                        .header("X-CSRF-Token", first.csrf))
                .andExpect(status().isOk());

        MvcResult thirdTask = mvc.perform(post("/api/volunteer/tasks").session(teacher)
                        .header("X-CSRF-Token", teacher.getAttribute("CSRF_TOKEN").toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "title", "半年内再次取消", "serviceDate", "2099-12-31", "durationHours", 1,
                                "reward", "NONE", "capacity", 1))))
                .andExpect(status().isOk()).andReturn();
        long thirdTaskId = objectMapper.readTree(thirdTask.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mvc.perform(post("/api/volunteer/tasks/{id}/signup", thirdTaskId).session(first.session)
                        .header("X-CSRF-Token", first.csrf))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/volunteer/tasks/{id}/signup", thirdTaskId).session(first.session)
                        .header("X-CSRF-Token", first.csrf))
                .andExpect(status().isConflict());
    }

    @Test
    void developerReleasePostsArePlainTextAndIdempotent() throws Exception {
        String version = "test-developer-release";
        UpdateLogService.Release release = new UpdateLogService.Release(version, LocalDate.of(2026, 12, 23),
                List.of(new UpdateLogService.Item("Fixed known issues", "Fixed known issues.",
                        "修复了已知问题", "修复了已知问题")),
                List.of(new UpdateLogService.Item(null, null, "中文技术日志", "仅保留中文说明")));
        try {
            updateLogService.publish(release, "test-admin");
            mvc.perform(get("/api/forum/posts"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].authorName").value("开发者"))
                    .andExpect(jsonPath("$.data[0].content").value(org.hamcrest.Matchers.containsString(version)))
                    .andExpect(jsonPath("$.data[0].content").value(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("<script>"))))
                    .andExpect(jsonPath("$.data[0].content").value(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("http://"))))
                    .andExpect(jsonPath("$.data[0].content").value(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("https://"))));
            assertThatThrownBy(() -> updateLogService.publish(release, "test-admin"))
                    .isInstanceOf(BusinessException.class);
            Integer posts = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM forum_posts WHERE student_hash = 'developer' AND moderation_reason = ?",
                    Integer.class, "VERSION_UPDATE:" + version);
            assertThat(posts).isEqualTo(1);
        } finally {
            jdbc.update("DELETE FROM forum_posts WHERE student_hash = 'developer' AND moderation_reason = ?",
                    "VERSION_UPDATE:" + version);
            jdbc.update("DELETE FROM update_logs WHERE version = ?", version);
        }
    }

    @Test
    void technicalReleaseNotesAcceptAndReturnChineseOnly() throws Exception {
        Login admin = adminLogin();
        String version = "test-chinese-only-logs";
        try {
            mvc.perform(post("/api/admin/updates").session(admin.session)
                            .header("X-CSRF-Token", admin.csrf)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                {"version":"test-chinese-only-logs","releaseDate":"2099-01-01",
                                "items":[{"titleEn":"Fixed known issues","descriptionEn":"Fixed known issues.",
                                "titleZh":"修复了已知问题","descriptionZh":"修复了已知问题"}],
                                "technicalItems":[{"titleEn":null,"descriptionEn":null,
                                "titleZh":"中文技术日志","descriptionZh":"仅保留中文说明"}]}
                                """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.technicalItems[0].titleEn").doesNotExist())
                    .andExpect(jsonPath("$.data.technicalItems[0].titleZh").value("中文技术日志"));
            mvc.perform(get("/api/admin/updates").session(admin.session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].version").value(version))
                    .andExpect(jsonPath("$.data[0].technicalItems[0].descriptionEn").doesNotExist())
                    .andExpect(jsonPath("$.data[0].technicalItems[0].descriptionZh").value("仅保留中文说明"));
        } finally {
            jdbc.update("DELETE FROM forum_posts WHERE student_hash = 'developer' AND moderation_reason = ?",
                    "VERSION_UPDATE:" + version);
            jdbc.update("DELETE FROM update_logs WHERE version = ?", version);
        }
    }

    @Test
    void allFiveServicesCanBeUnpublishedAndRestoredWithoutDataLoss() throws Exception {
        Login admin = adminLogin();
        Login student = login("张三");
        try {
            for (boolean enabled : List.of(false, true)) {
                var payload = new java.util.HashMap<String, Object>();
                payload.put("siteName", "校园服务");
                payload.put("siteDescription", "Campus services, all in one place.");
                payload.put("announcement", "Station announcement");
                payload.put("rules", "Be kind");
                payload.put("registrationOpen", false);
                payload.put("requestsOpen", true);
                payload.put("votesOpen", true);
                payload.put("forumOpen", enabled);
                payload.put("melodyOpen", enabled);
                payload.put("volunteerOpen", enabled);
                payload.put("cafeteriaOpen", enabled);
                payload.put("gpaOpen", enabled);
                mvc.perform(patch("/api/admin/settings").session(admin.session)
                                .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(payload)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.forumOpen").value(enabled))
                        .andExpect(jsonPath("$.data.melodyOpen").value(enabled))
                        .andExpect(jsonPath("$.data.volunteerOpen").value(enabled))
                        .andExpect(jsonPath("$.data.cafeteriaOpen").value(enabled))
                        .andExpect(jsonPath("$.data.gpaOpen").value(enabled));
                mvc.perform(get("/api/settings/public"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.forumOpen").value(enabled))
                        .andExpect(jsonPath("$.data.melodyOpen").value(enabled))
                        .andExpect(jsonPath("$.data.volunteerOpen").value(enabled))
                        .andExpect(jsonPath("$.data.cafeteriaOpen").value(enabled))
                        .andExpect(jsonPath("$.data.gpaOpen").value(enabled));
                if (!enabled) {
                    payload.remove("melodyOpen");
                    payload.remove("volunteerOpen");
                    payload.remove("cafeteriaOpen");
                    payload.remove("gpaOpen");
                    mvc.perform(patch("/api/admin/settings").session(admin.session)
                                    .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(payload)))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.data.melodyOpen").value(false))
                            .andExpect(jsonPath("$.data.volunteerOpen").value(false))
                            .andExpect(jsonPath("$.data.cafeteriaOpen").value(false))
                            .andExpect(jsonPath("$.data.gpaOpen").value(false));
                }
                int expected = enabled ? 200 : 503;
                mvc.perform(get("/api/forum/posts")).andExpect(status().is(expected));
                mvc.perform(get("/api/songs").param("filter", "pending")).andExpect(status().is(expected));
                mvc.perform(get("/api/volunteer/tasks")).andExpect(status().is(expected));
                mvc.perform(get("/api/cafeteria/menu")).andExpect(status().is(expected));
                mvc.perform(post("/api/gpa/calculate").session(student.session)
                                .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON).content(GPA_REQUEST))
                        .andExpect(status().is(expected));
                mvc.perform(get("/")).andExpect(status().isOk());
            }
        } finally {
            jdbc.update("UPDATE app_settings SET forum_open = TRUE, melody_open = TRUE, volunteer_open = TRUE, cafeteria_open = TRUE, gpa_open = TRUE WHERE id = 1");
        }
    }

    @Test
    void forumCanBeClosedAndReopenedWithoutDeletingExistingPosts() throws Exception {
        Login author = login("张三");
        MvcResult created = mvc.perform(multipart("/api/forum/posts")
                        .param("content", "论坛关闭恢复测试帖子").session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isOk()).andReturn();
        long postId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        Login admin = adminLogin();
        var closedSettings = new java.util.LinkedHashMap<String, Object>();
        closedSettings.put("siteName", "校园服务");
        closedSettings.put("siteDescription", "Campus services, all in one place.");
        closedSettings.put("announcement", "Welcome");
        closedSettings.put("rules", "Be kind");
        closedSettings.put("registrationOpen", true);
        closedSettings.put("requestsOpen", true);
        closedSettings.put("votesOpen", true);
        closedSettings.put("forumOpen", false);
        mvc.perform(patch("/api/admin/settings").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(closedSettings)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumOpen").value(false));
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumOpen").value(false));
        mvc.perform(get("/api/admin/settings").session(admin.session))
                .andExpect(status().isOk());
        mvc.perform(get("/api/forum/posts")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/forum/posts/{id}/comments", postId)).andExpect(status().isServiceUnavailable());
        mvc.perform(multipart("/api/forum/posts").param("content", "关闭期间禁止发帖").session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/forum/posts/{id}/like", postId).session(author.session)
                        .header("X-CSRF-Token", author.csrf))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/forum/posts/{id}/repost", postId).session(author.session)
                        .header("X-CSRF-Token", author.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("content", "关闭期间禁止转发"))))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(patch("/api/forum/posts/{id}/pin", postId).session(author.session)
                        .header("X-CSRF-Token", author.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":true}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/forum/moderation/queue").session(author.session))
                .andExpect(status().isServiceUnavailable());

        closedSettings.put("forumOpen", true);
        mvc.perform(patch("/api/admin/settings").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(closedSettings)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forumOpen").value(true));
        mvc.perform(get("/api/forum/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].content").value("论坛关闭恢复测试帖子"));
    }

    private Login register(String name, String birthDate) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/student/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("password", "example-password",
                                "name", name, "birthDate", birthDate))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("student"))
                .andExpect(jsonPath("$.data.name").value(name))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        return new Login(session, session.getAttribute(AuthSupport.CSRF_TOKEN).toString());
    }

    private Login login(String name) throws Exception {
        return login(name, "");
    }

    private Login login(String name, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/student/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("name", name, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("student"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        String csrf = session.getAttribute(AuthSupport.CSRF_TOKEN).toString();
        return new Login(session, csrf);
    }

    private Login adminLogin() throws Exception {
        return adminLogin("admin", "test-password");
    }

    private Login adminLogin(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("admin"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        return new Login(session, session.getAttribute(AuthSupport.CSRF_TOKEN).toString());
    }

    private void review(long songId, String reviewStatus) throws Exception {
        Login admin = adminLogin();
        mvc.perform(patch("/api/admin/songs/{id}/review", songId).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("status", reviewStatus))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewStatus").value(reviewStatus));
    }

    private long submit(Login login, String song, String artist) throws Exception {
        MvcResult result = mvc.perform(post("/api/songs").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "songName", song, "artist", artist, "message", "测试祝福"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.path("data").path("id").asLong();
    }

    private void submitExpectingConflict(Login login, String song, String artist) throws Exception {
        mvc.perform(post("/api/songs").session(login.session)
                        .header("X-CSRF-Token", login.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "songName", song, "artist", artist, "message", "重复提交"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("你已经提交过歌曲，每位学生每学期仅可点歌一次"));
    }

    private record Login(MockHttpSession session, String csrf) {
    }
}
