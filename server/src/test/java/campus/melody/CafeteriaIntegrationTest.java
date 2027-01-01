package campus.melody;

import campus.melody.service.CafeteriaAiService;
import campus.melody.service.ForumAiModerator;
import campus.melody.service.MediaStorageService;
import campus.melody.service.TurnstileService;
import campus.melody.web.AuthSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:cafeteria-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
class CafeteriaIntegrationTest {
    private static final LocalDate MENU_LOCAL_DATE = LocalDate.now(ZoneId.of("Asia/Shanghai"));
    private static final String MENU_DATE = MENU_LOCAL_DATE.toString();
    private static final LocalDate WEEK_START = MENU_LOCAL_DATE.with(DayOfWeek.MONDAY);
    private static final AtomicInteger FILE_IDS = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ForumAiModerator forumAiModerator;
    @MockitoBean TurnstileService turnstileService;
    @MockitoBean CafeteriaAiService cafeteriaAiService;
    @MockitoBean MediaStorageService mediaStorageService;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM cafeteria_comments");
        jdbc.update("DELETE FROM cafeteria_photos");
        jdbc.update("DELETE FROM cafeteria_dishes");
        jdbc.update("DELETE FROM cafeteria_menus");
        jdbc.update("DELETE FROM cafeteria_comment_phrases");
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "太咸", 0);
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "太淡", 1);
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "有腥味", 2);
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "有膻味", 3);
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "没熟", 4);
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "有异味", 5);
        jdbc.update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)", "有异物", 6);
        jdbc.update("DELETE FROM forum_moderators");
        when(mediaStorageService.storeCafeteriaImage(any())).thenAnswer(invocation ->
                new MediaStorageService.StoredMedia("00000000-0000-0000-0000-" + String.format("%012d", FILE_IDS.incrementAndGet()) + ".jpg", "image/jpeg"));
        when(cafeteriaAiService.moderatePhoto(any(byte[].class), anyString())).thenReturn(decision(ForumAiModerator.DecisionType.APPROVE));
        when(cafeteriaAiService.moderateComment(anyString())).thenReturn(decision(ForumAiModerator.DecisionType.APPROVE));
        when(forumAiModerator.moderate(anyString())).thenReturn(decision(ForumAiModerator.DecisionType.APPROVE));
    }

    @Test
    void adminSavesWeeklyTableAndDailyReadStaysCompatible() throws Exception {
        mvc.perform(get("/api/cafeteria/week").param("date", MENU_DATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.weekStart").value(WEEK_START.toString()))
                .andExpect(jsonPath("$.data.weekEnd").value(WEEK_START.plusDays(6).toString()))
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[0].dishes").isEmpty());
        Login admin = adminLogin();
        long menuId = createMenu(admin);

        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(menuId))
                .andExpect(jsonPath("$.data.dishes.length()").value(2))
                .andExpect(jsonPath("$.data.dishes[0].name").value("红烧肉"))
                .andExpect(jsonPath("$.data.dishes[0].meal").value("LUNCH"))
                .andExpect(jsonPath("$.data.dishes[1].name").value("清炒时蔬"))
                .andExpect(jsonPath("$.data.dishes[0].photoCount").value(0));

        int dayIndex = MENU_LOCAL_DATE.getDayOfWeek().getValue() - 1;
        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(weekPayload(WEEK_START, MENU_LOCAL_DATE,
                                List.of("红烧排骨", "清炒时蔬", "番茄蛋汤")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes.length()").value(3))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[0].name").value("红烧排骨"))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[2].name").value("番茄蛋汤"));
        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dishes.length()").value(3));
    }

    @Test
    void dailyMenuSeparatesThreeMealsAndPreservesLunchDishIds() throws Exception {
        Login admin = adminLogin();
        createMenu(admin);
        List<Long> originalLunchIds = jdbc.queryForList(
                "SELECT id FROM cafeteria_dishes WHERE name IN ('红烧肉', '清炒时蔬') ORDER BY id", Long.class);
        int dayIndex = MENU_LOCAL_DATE.getDayOfWeek().getValue() - 1;
        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mealPayload(WEEK_START, MENU_LOCAL_DATE,
                                List.of("豆浆", "包子"), List.of("红烧肉", "清炒时蔬"), List.of("牛肉面")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes.length()").value(5))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[0].meal").value("BREAKFAST"))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[0].name").value("豆浆"))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[2].meal").value("LUNCH"))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[2].name").value("红烧肉"))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[4].meal").value("DINNER"))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[4].name").value("牛肉面"));
        List<Long> preservedLunchIds = jdbc.queryForList(
                "SELECT id FROM cafeteria_dishes WHERE name IN ('红烧肉', '清炒时蔬') ORDER BY id", Long.class);
        assertThat(preservedLunchIds).isEqualTo(originalLunchIds);

        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(weekPayload(WEEK_START, MENU_LOCAL_DATE, List.of("午餐兼容菜")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes.length()").value(1))
                .andExpect(jsonPath("$.data.days[" + dayIndex + "].dishes[0].meal").value("LUNCH"));
    }

    @Test
    void weeklyTableRejectsNonMondayIncompleteAndMismatchedDays() throws Exception {
        Login admin = adminLogin();
        Map<String, Object> nonMonday = weekPayload(WEEK_START.plusDays(1), MENU_LOCAL_DATE, List.of("红烧肉"));
        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nonMonday)))
                .andExpect(status().isBadRequest());

        Map<String, Object> incomplete = new HashMap<>(weekPayload(WEEK_START, MENU_LOCAL_DATE, List.of("红烧肉")));
        incomplete.put("days", ((List<?>) incomplete.get("days")).subList(0, 6));
        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(incomplete)))
                .andExpect(status().isBadRequest());

        Map<String, Object> mismatched = new HashMap<>(weekPayload(WEEK_START, MENU_LOCAL_DATE, List.of("红烧肉")));
        List<Map<String, Object>> days = new ArrayList<>((List<Map<String, Object>>) mismatched.get("days"));
        days.set(0, Map.of("menuDate", WEEK_START.plusDays(1).toString(), "names", List.of("红烧肉")));
        mismatched.put("days", days);
        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatched)))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cafeteria_menus", Long.class)).isZero();
    }

    @Test
    void photosRequireLoginAndUncertainAiGoesToExistingStudentModerators() throws Exception {
        Login admin = adminLogin();
        long dishId = firstDishId(createMenu(admin));
        MockMultipartFile photo = new MockMultipartFile("image", "dish.jpg", "image/jpeg", new byte[]{1, 2, 3});

        mvc.perform(multipart("/api/cafeteria/dishes/{id}/photos", dishId).file(photo))
                .andExpect(status().isUnauthorized());

        Login student = login("张三");
        mvc.perform(multipart("/api/cafeteria/dishes/{id}/photos", dishId).file(photo)
                        .session(student.session).header("X-CSRF-Token", student.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("APPROVED"));
        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(jsonPath("$.data.dishes[0].photoCount").value(1));

        when(cafeteriaAiService.moderatePhoto(any(byte[].class), anyString()))
                .thenReturn(decision(ForumAiModerator.DecisionType.REJECT));
        MvcResult pendingResult = mvc.perform(multipart("/api/cafeteria/dishes/{id}/photos", dishId).file(photo)
                        .session(student.session).header("X-CSRF-Token", student.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("PENDING_REVIEW")).andReturn();
        long pendingPhotoId = data(pendingResult).path("id").asLong();
        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(jsonPath("$.data.dishes[0].photoCount").value(1));
        mvc.perform(get("/api/cafeteria/moderation/queue").session(student.session))
                .andExpect(status().isForbidden());

        grantModerator(admin, "张三");
        mvc.perform(get("/api/cafeteria/moderation/queue").session(student.session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].kind").value("PHOTO"))
                .andExpect(jsonPath("$.data[0].dishName").value("红烧肉"));
        mvc.perform(patch("/api/cafeteria/moderation/PHOTO/{id}", pendingPhotoId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decision", "APPROVED", "reason", "实物菜品图片"))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(jsonPath("$.data.dishes[0].photoCount").value(2));
        mvc.perform(patch("/api/cafeteria/moderation/PHOTO/{id}", pendingPhotoId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decision", "APPROVED"))))
                .andExpect(status().isConflict());
    }

    @Test
    void commentsAreModeratedAndHaveNoReplyRelationshipOrEndpoint() throws Exception {
        Login admin = adminLogin();
        long dishId = firstDishId(createMenu(admin));
        Login student = login("李四");
        mvc.perform(post("/api/cafeteria/dishes/{id}/comments", dishId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "太咸"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.moderationStatus").value("APPROVED"));

        when(cafeteriaAiService.moderateComment("需要人工判断的评价")).thenReturn(decision(ForumAiModerator.DecisionType.REVIEW));
        MvcResult pending = mvc.perform(post("/api/cafeteria/dishes/{id}/comments", dishId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "需要人工判断的评价"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.moderationStatus").value("PENDING_REVIEW")).andReturn();
        long commentId = data(pending).path("id").asLong();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cafeteria_comments", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'cafeteria_comments' AND column_name = 'parent_id'", Long.class)).isZero();

        grantModerator(admin, "李四");
        mvc.perform(patch("/api/cafeteria/moderation/COMMENT/{id}", commentId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decision", "APPROVED", "reason", "真实评价"))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(jsonPath("$.data.dishes[0].comments.length()").value(2))
                .andExpect(jsonPath("$.data.dishes[0].comments[0].content").value("太咸"))
                .andExpect(jsonPath("$.data.dishes[0].comments[0].parentId").doesNotExist())
                .andExpect(jsonPath("$.data.dishes[0].comments[0].replies").doesNotExist());
        mvc.perform(post("/api/cafeteria/comments/{id}/replies", commentId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"不允许回复\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void presetCommentsSkipReviewAndOrdinaryCommentsFailOpen() throws Exception {
        Login admin = adminLogin();
        long dishId = firstDishId(createMenu(admin));
        Login student = login("张三");
        mvc.perform(post("/api/cafeteria/dishes/{id}/comments", dishId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "太咸"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.message").value(org.hamcrest.Matchers.containsString("快捷评价已直接发布")));
        verify(cafeteriaAiService, never()).moderateComment("太咸");
        verify(forumAiModerator, never()).moderate(anyString());
        mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(jsonPath("$.data.dishes[0].comments.length()").value(1))
                .andExpect(jsonPath("$.data.dishes[0].comments[0].content").value("太咸"));
        assertThat(jdbc.queryForObject("SELECT moderated_by FROM cafeteria_comments WHERE content = '太咸'", String.class))
                .isEqualTo("SYSTEM");

        mvc.perform(post("/api/cafeteria/dishes/{id}/comments", dishId).session(student.session)
                        .header("X-CSRF-Token", student.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "普通口味反馈"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.moderationStatus").value("APPROVED"));
        verify(cafeteriaAiService).moderateComment("普通口味反馈");
        CafeteriaAiService withoutKey = new CafeteriaAiService(objectMapper, "", "", "test-model", 5);
        assertThat(withoutKey.moderateComment("任何普通评价").decision())
                .isEqualTo(ForumAiModerator.DecisionType.APPROVE);
    }

    @Test
    void phrasesAreSeededImportedDeduplicatedAndRemovable() throws Exception {
        mvc.perform(get("/api/cafeteria/phrases"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(7))
                .andExpect(jsonPath("$.data[0].content").value("太咸"))
                .andExpect(jsonPath("$.data[6].content").value("有异物"));
        Login admin = adminLogin();
        MockMultipartFile file = new MockMultipartFile("file", "phrases.txt", "text/plain", "太咸\n偏辣\n偏辣\n".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/cafeteria/phrases/import").file(file)
                        .session(admin.session).header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.addedCount").value(1))
                .andExpect(jsonPath("$.data.duplicateCount").value(2))
                .andExpect(jsonPath("$.data.phrases.length()").value(8));
        long id = jdbc.queryForObject("SELECT id FROM cafeteria_comment_phrases WHERE content = '偏辣'", Long.class);
        mvc.perform(delete("/api/admin/cafeteria/phrases/{id}", id).session(admin.session)
                        .header("X-CSRF-Token", admin.csrf))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cafeteria/phrases"))
                .andExpect(jsonPath("$.data.length()").value(7));

        Login student = login("张三");
        mvc.perform(get("/api/admin/cafeteria/phrases").session(student.session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void weeklyCafeteriaAssetsAreConnectedWithoutMenuOcr() throws Exception {
        String index = mvc.perform(get("/index.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String admin = mvc.perform(get("/admin.html")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String script = Files.readString(Path.of("src/main/resources/static/cafeteria.js"), StandardCharsets.UTF_8);
        String adminScript = Files.readString(Path.of("src/main/resources/static/admin-cafeteria.js"), StandardCharsets.UTF_8);
        String css = Files.readString(Path.of("src/main/resources/static/cafeteria.css"), StandardCharsets.UTF_8);
        assertThat(index).contains("id=\"cafeteria-nav\"", "id=\"cafeteria-view\"", "cafeteria.js", "cafeteria.css", "1.3.8",
                "id=\"cafeteria-week-days\"", "id=\"cafeteria-previous-week\"", "id=\"cafeteria-next-week\"", "20261230-meal-menu",
                "https://github.com/GoatYang123/CampusServices", "rel=\"noopener noreferrer\"");
        assertThat(admin).contains("data-admin-panel=\"cafeteria\"", "admin-cafeteria.js", "id=\"admin-cafeteria-week-form\"",
                "id=\"admin-cafeteria-week-body\"", "20261230-meal-table-2")
                .doesNotContain("admin-cafeteria-upload-form", "admin-cafeteria-image", "MENU OCR", "Recognize &amp; publish");
        assertThat(script).contains("const form = event.currentTarget;", "form.reset()", "/api/cafeteria/week", "renderWeekDays", "cafeteria-meal-section")
                .doesNotContain("event.currentTarget.reset()", "AI 识别菜单");
        assertThat(adminScript).contains("/api/admin/cafeteria/week", "method: \"PUT\"", "createDishRow", "collectWeekDays", "collectMealNames", "day.breakfast.length", "day.lunch.length", "day.dinner.length", "BREAKFAST", "LUNCH", "DINNER")
                .doesNotContain("admin-cafeteria-image", "recognizeMenu", "AI 识别");
        assertThat(CafeteriaAiService.class.getMethods()).noneMatch(method -> method.getName().equals("recognizeMenu"));
        assertThat(css).contains("#admin-cafeteria-week-form { min-width: 0; }", ".admin-cafeteria-week-table-wrap { width: 100%; min-width: 0;",
                ".cafeteria-week-day {");
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.siteVersion").value("1.3.8"));
        mvc.perform(get("/api/updates/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value("1.3.8"))
                .andExpect(jsonPath("$.data.items[0].titleZh").value("账号与论坛"))
                .andExpect(jsonPath("$.data.items[0].descriptionZh").value("完善了登录和注册，优化了论坛的显示界面"));
        mvc.perform(get("/api/forum/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].authorName").value("开发者"))
                .andExpect(jsonPath("$.data[0].content").value(org.hamcrest.Matchers.containsString("版本更新｜1.3.8")));
    }

    private long createMenu(Login admin) throws Exception {
        mvc.perform(put("/api/admin/cafeteria/week").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(weekPayload(WEEK_START, MENU_LOCAL_DATE, List.of("红烧肉", "清炒时蔬")))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.days.length()").value(7));
        MvcResult result = mvc.perform(get("/api/cafeteria/menu").param("date", MENU_DATE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.dishes.length()").value(2)).andReturn();
        return data(result).path("id").asLong();
    }

    private static Map<String, Object> weekPayload(LocalDate weekStart, LocalDate dishDate, List<String> names) {
        List<Map<String, Object>> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate menuDate = weekStart.plusDays(i);
            days.add(Map.of("menuDate", menuDate.toString(), "names", menuDate.equals(dishDate) ? names : List.of()));
        }
        return Map.of("weekStart", weekStart.toString(), "days", days);
    }

    private static Map<String, Object> mealPayload(LocalDate weekStart, LocalDate dishDate,
                                                   List<String> breakfast, List<String> lunch, List<String> dinner) {
        List<Map<String, Object>> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate menuDate = weekStart.plusDays(i);
            days.add(Map.of("menuDate", menuDate.toString(),
                    "breakfast", menuDate.equals(dishDate) ? breakfast : List.of(),
                    "lunch", menuDate.equals(dishDate) ? lunch : List.of(),
                    "dinner", menuDate.equals(dishDate) ? dinner : List.of()));
        }
        return Map.of("weekStart", weekStart.toString(), "days", days);
    }

    private long firstDishId(long menuId) {
        return jdbc.queryForObject("SELECT id FROM cafeteria_dishes WHERE menu_id = ? ORDER BY item_order LIMIT 1", Long.class, menuId);
    }

    private void grantModerator(Login admin, String name) throws Exception {
        mvc.perform(patch("/api/admin/students/moderator").session(admin.session)
                        .header("X-CSRF-Token", admin.csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "enabled", true))))
                .andExpect(status().isOk());
    }

    private static ForumAiModerator.Decision decision(ForumAiModerator.DecisionType type) {
        return new ForumAiModerator.Decision(type, "Test AI decision / 测试 AI 审核", 0.99, "test-vision");
    }

    private Login login(String name) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk()).andReturn();
        HttpSession session = result.getRequest().getSession(false);
        return new Login((MockHttpSession) session, data(result).path("csrfToken").asText());
    }

    private Login adminLogin() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/admin/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", "admin", "password", "test-password"))))
                .andExpect(status().isOk()).andReturn();
        HttpSession session = result.getRequest().getSession(false);
        return new Login((MockHttpSession) session, data(result).path("csrfToken").asText());
    }

    private JsonNode data(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }

    private record Login(MockHttpSession session, String csrf) {}
}
