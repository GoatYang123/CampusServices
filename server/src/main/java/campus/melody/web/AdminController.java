package campus.melody.web;

import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.service.ForumModeratorService;
import campus.melody.service.StudentRegistrationService;
import campus.melody.service.StudentService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final SongRepository songs;
    private final SettingsRepository settings;
    private final OperationLogRepository logs;
    private final StudentService students;
    private final StudentRegistrationService registrations;
    private final ForumModeratorService moderators;

    public AdminController(SongRepository songs, SettingsRepository settings, OperationLogRepository logs,
                           StudentService students, StudentRegistrationService registrations,
                           ForumModeratorService moderators) {
        this.songs = songs;
        this.settings = settings;
        this.logs = logs;
        this.students = students;
        this.registrations = registrations;
        this.moderators = moderators;
    }

    @GetMapping("/songs")
    public Map<String, Object> songs(@RequestParam(defaultValue = "review") String filter,
                                     @RequestParam(required = false) String query,
                                     HttpSession session) {
        AuthSupport.requireAdmin(session);
        if (!List.of("all", "review", "pending", "played", "rejected").contains(filter)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Unsupported song filter / 不支持的歌曲筛选方式");
        }
        if (query != null && query.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Search terms are limited to 80 characters / 搜索关键词最多 80 个字符");
        }
        List<SongDto> result = songs.findAdmin(filter, query).stream().map(SongDto::adminView).toList();
        return ApiResponse.ok(result);
    }

    @PatchMapping("/songs/{id}/review")
    public Map<String, Object> review(@PathVariable long id,
                                      @Valid @RequestBody ReviewRequest body,
                                      HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String reviewStatus = body.status().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED").contains(reviewStatus)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Unsupported review decision / 不支持的审核状态");
        }
        if (!songs.setReviewStatus(id, reviewStatus, admin)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "A played song cannot be reviewed again / 已播放歌曲不能重新审核");
        }
        boolean approved = reviewStatus.equals("APPROVED");
        logs.add(admin, approved ? "审核通过 / Approved" : "审核拒绝 / Rejected", "Song request / 点歌 #" + id);
        return ApiResponse.ok(Map.of("id", id, "reviewStatus", reviewStatus));
    }

    @PatchMapping("/songs/{id}/played")
    public Map<String, Object> setPlayed(@PathVariable long id,
                                         @Valid @RequestBody PlayedRequest body,
                                         HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        if (!songs.setPlayed(id, body.played())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Only approved songs can change playback state / 只有审核通过的歌曲才能修改播放状态");
        }
        logs.add(admin, body.played() ? "标记已播放 / Marked played" : "恢复待播放 / Returned to Up Next",
                "Song request / 点歌 #" + id);
        return ApiResponse.ok(Map.of("id", id, "played", body.played()));
    }

    @DeleteMapping("/songs/{id}")
    public Map<String, Object> delete(@PathVariable long id, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        if (!songs.delete(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND,
                    "Song request not found / 未找到该点歌记录");
        }
        logs.add(admin, "删除点歌 / Deleted request", "Song request / 点歌 #" + id);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @GetMapping("/students")
    public Map<String, Object> students(HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(moderators.studentAccessList());
    }

    @PostMapping("/students")
    public Map<String, Object> addStudent(@Valid @RequestBody StudentRequest body,
                                          HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String name = students.add(body.name());
        logs.add(admin, "添加学生 / Added student", name);
        return ApiResponse.ok(Map.of("name", name, "studentCount", students.count()));
    }

    @PostMapping(value = "/students/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> addStudentsFromTxt(@RequestParam("file") MultipartFile file,
                                                  HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String filename = file.getOriginalFilename();
        if (file.isEmpty() || filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Choose a non-empty UTF-8 TXT file / 请选择非空的 UTF-8 TXT 文件");
        }
        if (file.getSize() > 1_000_000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "TXT files are limited to 1 MB / TXT 文件不能超过 1 MB");
        }
        List<String> lines = decodeUtf8(file).lines().toList();
        if (lines.size() > 5000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Each import is limited to 5,000 rows / 每次最多导入 5,000 行");
        }
        StudentService.BatchAddResult result = students.addBatch(lines);
        logs.add(admin, "批量添加学生 / Batch student import",
                "Added " + result.addedCount() + ", duplicates skipped " + result.duplicateCount());
        return ApiResponse.ok(result);
    }

    @DeleteMapping("/students")
    public Map<String, Object> removeStudent(@Valid @RequestBody StudentRequest body,
                                             HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String name = students.remove(body.name());
        registrations.remove(name);
        moderators.revoke(name);
        logs.add(admin, "删除学生 / Removed student", name);
        return ApiResponse.ok(Map.of("name", name, "studentCount", students.count()));
    }

    @PatchMapping("/students/moderator")
    public Map<String, Object> setForumModerator(@Valid @RequestBody ModeratorRequest body,
                                                 HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        ForumModeratorService.StudentForumAccess access = moderators.setModerator(
                body.name(), body.enabled(), admin);
        logs.add(admin, body.enabled() ? "授予学生审核员权限" : "收回学生审核员权限", access.name());
        return ApiResponse.ok(access);
    }

    @GetMapping("/settings")
    public Map<String, Object> getSettings(HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(settings.get());
    }

    @PatchMapping("/settings")
    public Map<String, Object> updateSettings(@Valid @RequestBody SettingsRequest body,
                                              HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        settings.update(body.siteName().strip(), body.siteDescription().strip(),
                body.announcement().strip(), body.rules().strip(), body.registrationOpen(),
                body.requestsOpen(), body.votesOpen());
        logs.add(admin, "更新网站与开放设置 / Updated site settings", "System settings / 系统设置");
        return ApiResponse.ok(settings.get());
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(logs.latest());
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(Map.of(
                "reviewCount", songs.countByReviewStatus("PENDING"),
                "pendingCount", songs.countApproved(false),
                "playedCount", songs.countApproved(true),
                "studentCount", students.count()));
    }

    private static String decodeUtf8(MultipartFile file) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(file.getBytes()))
                    .toString();
        } catch (CharacterCodingException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "The TXT file must use UTF-8 encoding / TXT 文件必须使用 UTF-8 编码");
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read the uploaded file / 无法读取上传文件，请稍后重试");
        }
    }

    public record ReviewRequest(@NotBlank String status) {
    }

    public record PlayedRequest(@NotNull Boolean played) {
    }

    public record StudentRequest(
            @NotBlank(message = "Student name is required / 请输入学生姓名")
            @Size(max = 80, message = "Student names are limited to 80 characters / 学生姓名最多 80 个字符")
            String name) {
    }

    public record ModeratorRequest(
            @NotBlank(message = "Student name is required / 请输入学生姓名")
            @Size(max = 80, message = "Student names are limited to 80 characters / 学生姓名最多 80 个字符")
            String name,
            @NotNull(message = "Moderator permission is required / 请指定审核员权限") Boolean enabled) {
    }

    public record SettingsRequest(
            @NotBlank(message = "Site name is required / 网站名称不能为空")
            @Size(max = 120, message = "Site name is limited to 120 characters / 网站名称最多 120 个字符") String siteName,
            @NotBlank(message = "Site description is required / 网站简介不能为空")
            @Size(max = 2000, message = "Site description is limited to 2000 characters / 网站简介最多 2000 个字符") String siteDescription,
            @NotBlank(message = "Announcement is required / 公告不能为空")
            @Size(max = 5000, message = "Announcement is limited to 5000 characters / 公告最多 5000 个字符") String announcement,
            @NotBlank(message = "Rules are required / 规则不能为空")
            @Size(max = 10000, message = "Rules are limited to 10000 characters / 规则最多 10000 个字符") String rules,
            @NotNull Boolean registrationOpen,
            @NotNull Boolean requestsOpen,
            @NotNull Boolean votesOpen) {
    }
}
