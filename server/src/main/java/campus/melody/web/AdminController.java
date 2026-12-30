/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  jakarta.validation.Valid
 *  jakarta.validation.constraints.NotBlank
 *  jakarta.validation.constraints.NotBlank$List
 *  jakarta.validation.constraints.NotNull
 *  jakarta.validation.constraints.NotNull$List
 *  jakarta.validation.constraints.Size
 *  jakarta.validation.constraints.Size$List
 *  org.springframework.http.HttpStatus
 *  org.springframework.web.bind.annotation.DeleteMapping
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PatchMapping
 *  org.springframework.web.bind.annotation.PathVariable
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.RequestBody
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RequestParam
 *  org.springframework.web.bind.annotation.RestController
 *  org.springframework.web.multipart.MultipartFile
 */
package campus.melody.web;

import campus.melody.model.AppSettings;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.service.ForumModeratorService;
import campus.melody.service.HashService;
import campus.melody.service.PersistentLoginService;
import campus.melody.service.ProfileService;
import campus.melody.service.StudentRegistrationService;
import campus.melody.service.StudentService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import campus.melody.web.SongDto;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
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

@RestController
@RequestMapping(value={"/api/admin"})
public class AdminController {
    private final SongRepository songs;
    private final SettingsRepository settings;
    private final OperationLogRepository logs;
    private final StudentService students;
    private final StudentRegistrationService registrations;
    private final ForumModeratorService moderators;
    private final PersistentLoginService persistentLogins;
    private final HashService hashes;
    private final ProfileService profiles;

    public AdminController(SongRepository songRepository, SettingsRepository settingsRepository, OperationLogRepository operationLogRepository, StudentService studentService, StudentRegistrationService studentRegistrationService, ForumModeratorService forumModeratorService, PersistentLoginService persistentLoginService, HashService hashService, ProfileService profileService) {
        this.songs = songRepository;
        this.settings = settingsRepository;
        this.logs = operationLogRepository;
        this.students = studentService;
        this.registrations = studentRegistrationService;
        this.moderators = forumModeratorService;
        this.persistentLogins = persistentLoginService;
        this.hashes = hashService;
        this.profiles = profileService;
    }

    @GetMapping(value={"/songs"})
    public Map<String, Object> songs(@RequestParam(name="filter", defaultValue="review") String string, @RequestParam(name="query", required=false) String string2, HttpSession httpSession) {
        AuthSupport.requireAdmin(httpSession);
        if (!List.of("all", "review", "pending", "played", "rejected").contains(string)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported song filter / \u4e0d\u652f\u6301\u7684\u6b4c\u66f2\u7b5b\u9009\u65b9\u5f0f");
        }
        if (string2 != null && string2.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Search terms are limited to 80 characters / \u641c\u7d22\u5173\u952e\u8bcd\u6700\u591a 80 \u4e2a\u5b57\u7b26");
        }
        List<SongDto> list = this.songs.findAdmin(string, string2).stream().map(SongDto::adminView).toList();
        return ApiResponse.ok(list);
    }

    @PatchMapping(value={"/songs/{id}/review"})
    public Map<String, Object> review(@PathVariable("id") long l, @Valid @RequestBody ReviewRequest reviewRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        String string2 = reviewRequest.status().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED").contains(string2)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported review decision / \u4e0d\u652f\u6301\u7684\u5ba1\u6838\u72b6\u6001");
        }
        if (!this.songs.setReviewStatus(l, string2, string)) {
            throw new BusinessException(HttpStatus.CONFLICT, "A played song cannot be reviewed again / \u5df2\u64ad\u653e\u6b4c\u66f2\u4e0d\u80fd\u91cd\u65b0\u5ba1\u6838");
        }
        boolean bl = string2.equals("APPROVED");
        this.logs.add(string, bl ? "\u5ba1\u6838\u901a\u8fc7 / Approved" : "\u5ba1\u6838\u62d2\u7edd / Rejected", "Song request / \u70b9\u6b4c #" + l);
        return ApiResponse.ok(Map.of("id", l, "reviewStatus", string2));
    }

    @PatchMapping(value={"/songs/{id}/played"})
    public Map<String, Object> setPlayed(@PathVariable("id") long l, @Valid @RequestBody PlayedRequest playedRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        if (!this.songs.setPlayed(l, playedRequest.played())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Only approved songs can change playback state / \u53ea\u6709\u5ba1\u6838\u901a\u8fc7\u7684\u6b4c\u66f2\u624d\u80fd\u4fee\u6539\u64ad\u653e\u72b6\u6001");
        }
        this.logs.add(string, playedRequest.played() != false ? "\u6807\u8bb0\u5df2\u64ad\u653e / Marked played" : "\u6062\u590d\u5f85\u64ad\u653e / Returned to Up Next", "Song request / \u70b9\u6b4c #" + l);
        return ApiResponse.ok(Map.of("id", l, "played", playedRequest.played()));
    }

    @DeleteMapping(value={"/songs/{id}"})
    public Map<String, Object> delete(@PathVariable("id") long l, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        if (!this.songs.delete(l)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Song request not found / \u672a\u627e\u5230\u8be5\u70b9\u6b4c\u8bb0\u5f55");
        }
        this.logs.add(string, "\u5220\u9664\u70b9\u6b4c / Deleted request", "Song request / \u70b9\u6b4c #" + l);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @GetMapping(value={"/students"})
    public Map<String, Object> students(HttpSession httpSession) {
        AuthSupport.requireAdmin(httpSession);
        return ApiResponse.ok(this.moderators.studentAccessList());
    }

    @PostMapping(value={"/students"})
    public Map<String, Object> addStudent(@Valid @RequestBody StudentRequest studentRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        String string2 = this.students.add(studentRequest.name());
        this.logs.add(string, "\u6dfb\u52a0\u5b66\u751f / Added student", string2);
        return ApiResponse.ok(Map.of("name", string2, "studentCount", this.students.count()));
    }

    @PostMapping(value={"/students/batch"}, consumes={"multipart/form-data"})
    public Map<String, Object> addStudentsFromTxt(@RequestParam(value="file") MultipartFile multipartFile, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        String string2 = multipartFile.getOriginalFilename();
        if (multipartFile.isEmpty() || string2 == null || !string2.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose a non-empty UTF-8 TXT file / \u8bf7\u9009\u62e9\u975e\u7a7a\u7684 UTF-8 TXT \u6587\u4ef6");
        }
        if (multipartFile.getSize() > 1000000L) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "TXT files are limited to 1 MB / TXT \u6587\u4ef6\u4e0d\u80fd\u8d85\u8fc7 1 MB");
        }
        List<String> list = AdminController.decodeUtf8(multipartFile).lines().toList();
        if (list.size() > 5000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Each import is limited to 5,000 rows / \u6bcf\u6b21\u6700\u591a\u5bfc\u5165 5,000 \u884c");
        }
        StudentService.BatchAddResult batchAddResult = this.students.addBatch(list);
        this.logs.add(string, "\u6279\u91cf\u6dfb\u52a0\u5b66\u751f / Batch student import", "Added " + batchAddResult.addedCount() + ", duplicates skipped " + batchAddResult.duplicateCount());
        return ApiResponse.ok(batchAddResult);
    }

    @DeleteMapping(value={"/students"})
    public Map<String, Object> removeStudent(@Valid @RequestBody StudentRequest studentRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        String string2 = this.students.remove(studentRequest.name());
        this.registrations.remove(string2);
        this.moderators.revoke(string2);
        this.persistentLogins.revokeStudent(this.hashes.studentHash(string2));
        this.profiles.remove(this.hashes.studentHash(string2));
        this.logs.add(string, "\u5220\u9664\u5b66\u751f / Removed student", string2);
        return ApiResponse.ok(Map.of("name", string2, "studentCount", this.students.count()));
    }

    @PatchMapping(value={"/students/moderator"})
    public Map<String, Object> setForumModerator(@Valid @RequestBody ModeratorRequest moderatorRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        ForumModeratorService.StudentForumAccess studentForumAccess = this.moderators.setModerator(moderatorRequest.name(), moderatorRequest.enabled(), string);
        this.logs.add(string, moderatorRequest.enabled() != false ? "\u6388\u4e88\u5b66\u751f\u5ba1\u6838\u5458\u6743\u9650" : "\u6536\u56de\u5b66\u751f\u5ba1\u6838\u5458\u6743\u9650", studentForumAccess.name());
        return ApiResponse.ok(studentForumAccess);
    }

    @PatchMapping(value={"/students/song-moderator"})
    public Map<String, Object> setSongModerator(@Valid @RequestBody ModeratorRequest moderatorRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        ForumModeratorService.StudentForumAccess studentForumAccess = this.moderators.setSongModerator(moderatorRequest.name(), moderatorRequest.enabled(), string);
        this.logs.add(string, moderatorRequest.enabled() != false ? "授予点歌审核员权限" : "收回点歌审核员权限", studentForumAccess.name());
        return ApiResponse.ok(studentForumAccess);
    }

    @PatchMapping(value={"/students/video-uploader"})
    public Map<String, Object> setVideoUploader(@Valid @RequestBody VideoUploaderRequest videoUploaderRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        ForumModeratorService.StudentForumAccess studentForumAccess = this.moderators.setVideoUploader(videoUploaderRequest.name(), videoUploaderRequest.enabled(), string);
        this.logs.add(string, videoUploaderRequest.enabled() != false ? "\u6388\u4e88\u89c6\u9891\u53d1\u5e03\u6743\u9650" : "\u6536\u56de\u89c6\u9891\u53d1\u5e03\u6743\u9650", studentForumAccess.name());
        return ApiResponse.ok(studentForumAccess);
    }

    @PostMapping("/songs/bulk")
    public Map<String, Object> bulkSongs(@RequestBody BulkSongsRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String action = request.action() == null ? "" : request.action().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVE", "REJECT", "DELETE").contains(action)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported bulk song action / 不支持的歌曲批量操作");
        }
        if (request.ids() == null || request.ids().isEmpty() || request.ids().size() > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Select 1–100 songs / 请选择 1–100 首歌曲");
        }
        Set<Long> ids = new LinkedHashSet<>(request.ids());
        if (ids.contains(null)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Song IDs cannot be empty / 歌曲编号不能为空");
        }
        int updated = 0;
        for (long id : ids) {
            boolean changed = switch (action) {
                case "APPROVE" -> songs.setReviewStatus(id, "APPROVED", admin);
                case "REJECT" -> songs.setReviewStatus(id, "REJECTED", admin);
                default -> songs.delete(id);
            };
            if (changed) updated++;
        }
        logs.add(admin, "批量歌曲操作 / Bulk song action", action + " · " + updated + " songs");
        return ApiResponse.ok(Map.of("action", action, "requested", ids.size(), "updated", updated));
    }

    @PostMapping("/students/bulk")
    public Map<String, Object> bulkStudents(@RequestBody BulkStudentsRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String action = request.action() == null ? "" : request.action().strip().toUpperCase(Locale.ROOT);
        if (!List.of("FORUM_GRANT", "FORUM_REVOKE", "SONG_GRANT", "SONG_REVOKE", "VIDEO_GRANT", "VIDEO_REVOKE", "DELETE").contains(action)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported bulk student action / 不支持的学生批量操作");
        }
        if (request.names() == null || request.names().isEmpty() || request.names().size() > 200) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Select 1–200 students / 请选择 1–200 名学生");
        }
        Set<String> names = new LinkedHashSet<>(request.names());
        for (String name : names) {
            if (name == null || students.authenticate(name).isEmpty()) {
                throw new BusinessException(HttpStatus.NOT_FOUND,
                        "Every selected student must be on the roster / 所有选中学生都必须在名单中");
            }
        }
        if (action.equals("DELETE") && students.count() - names.size() < 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "The roster must contain at least one student / 学生名单至少需要保留一人");
        }
        int updated = 0;
        for (String name : names) {
            switch (action) {
                case "FORUM_GRANT" -> moderators.setModerator(name, true, admin);
                case "FORUM_REVOKE" -> moderators.setModerator(name, false, admin);
                case "SONG_GRANT" -> moderators.setSongModerator(name, true, admin);
                case "SONG_REVOKE" -> moderators.setSongModerator(name, false, admin);
                case "VIDEO_GRANT" -> moderators.setVideoUploader(name, true, admin);
                case "VIDEO_REVOKE" -> moderators.setVideoUploader(name, false, admin);
                default -> {
                    String removed = students.remove(name);
                    registrations.remove(removed);
                    moderators.revoke(removed);
                    persistentLogins.revokeStudent(hashes.studentHash(removed));
                    profiles.remove(hashes.studentHash(removed));
                }
            }
            updated++;
        }
        logs.add(admin, "批量学生操作 / Bulk student action", action + " · " + updated + " students");
        return ApiResponse.ok(Map.of("action", action, "requested", names.size(), "updated", updated,
                "studentCount", students.count()));
    }

    @GetMapping(value={"/settings"})
    public Map<String, Object> getSettings(HttpSession httpSession) {
        AuthSupport.requireAdmin(httpSession);
        return ApiResponse.ok(this.settings.get());
    }

    @PatchMapping(value={"/settings"})
    public Map<String, Object> updateSettings(@Valid @RequestBody SettingsRequest settingsRequest, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        AppSettings current = this.settings.get();
        String requestedSkin = textOrDefault(settingsRequest.siteSkin(), current.siteSkin()).toUpperCase(java.util.Locale.ROOT);
        // 普通管理员可保存其他设置，但只有超级管理员能实际改变皮肤。
        if (!requestedSkin.equals(current.siteSkin())) {
            AuthSupport.requireSuperAdmin(httpSession);
        }
        this.settings.update(settingsRequest.siteName().strip(), settingsRequest.siteDescription().strip(), settingsRequest.announcement().strip(), settingsRequest.rules().strip(), settingsRequest.registrationOpen(), settingsRequest.requestsOpen(), settingsRequest.votesOpen(), settingsRequest.forumOpen() == null ? current.forumOpen() : settingsRequest.forumOpen(),
            settingsRequest.melodyOpen() == null ? current.melodyOpen() : settingsRequest.melodyOpen(),
            settingsRequest.volunteerOpen() == null ? current.volunteerOpen() : settingsRequest.volunteerOpen(),
            settingsRequest.cafeteriaOpen() == null ? current.cafeteriaOpen() : settingsRequest.cafeteriaOpen(),
            settingsRequest.gpaOpen() == null ? current.gpaOpen() : settingsRequest.gpaOpen(),
            settingsRequest.volunteerGraduationHours() == null ? 40 : settingsRequest.volunteerGraduationHours(),
            textOrDefault(settingsRequest.forumTitle(), current.forumTitle()), textOrDefault(settingsRequest.forumSubtitle(), current.forumSubtitle()),
            textOrDefault(settingsRequest.melodyTitle(), current.melodyTitle()), textOrDefault(settingsRequest.melodySubtitle(), current.melodySubtitle()),
            textOrDefault(settingsRequest.volunteerTitle(), current.volunteerTitle()), textOrDefault(settingsRequest.volunteerSubtitle(), current.volunteerSubtitle()),
            textOrDefault(settingsRequest.gpaTitle(), current.gpaTitle()), textOrDefault(settingsRequest.gpaSubtitle(), current.gpaSubtitle()), requestedSkin,
            current.songReviewRequired(), current.semesterRequestLimit());
        this.logs.add(string, "\u66f4\u65b0\u7f51\u7ad9\u4e0e\u5f00\u653e\u8bbe\u7f6e / Updated site settings", "System settings / \u7cfb\u7edf\u8bbe\u7f6e");
        return ApiResponse.ok(this.settings.get());
    }

    @GetMapping(value={"/logs"})
    public Map<String, Object> logs(HttpSession httpSession) {
        AuthSupport.requireAdmin(httpSession);
        return ApiResponse.ok(this.logs.latest());
    }

    @GetMapping(value={"/summary"})
    public Map<String, Object> summary(HttpSession httpSession) {
        AuthSupport.requireAdmin(httpSession);
        return ApiResponse.ok(Map.of("reviewCount", this.songs.countByReviewStatus("PENDING"), "pendingCount", this.songs.countApproved(false), "playedCount", this.songs.countApproved(true), "studentCount", this.students.count()));
    }

    private static String decodeUtf8(MultipartFile multipartFile) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(multipartFile.getBytes())).toString();
        }
        catch (CharacterCodingException characterCodingException) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "The TXT file must use UTF-8 encoding / TXT \u6587\u4ef6\u5fc5\u987b\u4f7f\u7528 UTF-8 \u7f16\u7801");
        }
        catch (IOException iOException) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the uploaded file / \u65e0\u6cd5\u8bfb\u53d6\u4e0a\u4f20\u6587\u4ef6\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5");
        }
    }

    public record ReviewRequest(@NotBlank String status) {
    }

    public record PlayedRequest(@NotNull Boolean played) {
    }

    public record StudentRequest(@NotBlank(message="Student name is required / \u8bf7\u8f93\u5165\u5b66\u751f\u59d3\u540d") @Size(max=80, message="Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26") @NotBlank(message="Student name is required / \u8bf7\u8f93\u5165\u5b66\u751f\u59d3\u540d") @Size(max=80, message="Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26") String name) {
    }

    public record ModeratorRequest(@NotBlank(message="Student name is required / \u8bf7\u8f93\u5165\u5b66\u751f\u59d3\u540d") @Size(max=80, message="Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26") @NotBlank(message="Student name is required / \u8bf7\u8f93\u5165\u5b66\u751f\u59d3\u540d") @Size(max=80, message="Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26") String name, @NotNull(message="Moderator permission is required / \u8bf7\u6307\u5b9a\u5ba1\u6838\u5458\u6743\u9650") @NotNull(message="Moderator permission is required / \u8bf7\u6307\u5b9a\u5ba1\u6838\u5458\u6743\u9650") Boolean enabled) {
    }

    public record VideoUploaderRequest(@NotBlank(message="Student name is required / \u8bf7\u8f93\u5165\u5b66\u751f\u59d3\u540d") @Size(max=80, message="Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26") @NotBlank(message="Student name is required / \u8bf7\u8f93\u5165\u5b66\u751f\u59d3\u540d") @Size(max=80, message="Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26") String name, @NotNull(message="Video permission is required / \u8bf7\u6307\u5b9a\u89c6\u9891\u53d1\u5e03\u6743\u9650") @NotNull(message="Video permission is required / \u8bf7\u6307\u5b9a\u89c6\u9891\u53d1\u5e03\u6743\u9650") Boolean enabled) {
    }

    private static String textOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    public record BulkSongsRequest(List<Long> ids, String action) {
    }

    public record BulkStudentsRequest(List<String> names, String action) {
    }

    public record SettingsRequest(@NotBlank(message="Site name is required / \u7f51\u7ad9\u540d\u79f0\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=120, message="Site name is limited to 120 characters / \u7f51\u7ad9\u540d\u79f0\u6700\u591a 120 \u4e2a\u5b57\u7b26") @NotBlank(message="Site name is required / \u7f51\u7ad9\u540d\u79f0\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=120, message="Site name is limited to 120 characters / \u7f51\u7ad9\u540d\u79f0\u6700\u591a 120 \u4e2a\u5b57\u7b26") String siteName, @NotBlank(message="Site description is required / \u7f51\u7ad9\u7b80\u4ecb\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=2000, message="Site description is limited to 2000 characters / \u7f51\u7ad9\u7b80\u4ecb\u6700\u591a 2000 \u4e2a\u5b57\u7b26") @NotBlank(message="Site description is required / \u7f51\u7ad9\u7b80\u4ecb\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=2000, message="Site description is limited to 2000 characters / \u7f51\u7ad9\u7b80\u4ecb\u6700\u591a 2000 \u4e2a\u5b57\u7b26") String siteDescription, @NotBlank(message="Announcement is required / \u516c\u544a\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=5000, message="Announcement is limited to 5000 characters / \u516c\u544a\u6700\u591a 5000 \u4e2a\u5b57\u7b26") @NotBlank(message="Announcement is required / \u516c\u544a\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=5000, message="Announcement is limited to 5000 characters / \u516c\u544a\u6700\u591a 5000 \u4e2a\u5b57\u7b26") String announcement, @NotBlank(message="Rules are required / \u89c4\u5219\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=10000, message="Rules are limited to 10000 characters / \u89c4\u5219\u6700\u591a 10000 \u4e2a\u5b57\u7b26") @NotBlank(message="Rules are required / \u89c4\u5219\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=10000, message="Rules are limited to 10000 characters / \u89c4\u5219\u6700\u591a 10000 \u4e2a\u5b57\u7b26") String rules, @NotNull Boolean registrationOpen, @NotNull Boolean requestsOpen, @NotNull Boolean votesOpen, Boolean forumOpen,
        Boolean melodyOpen, Boolean volunteerOpen, Boolean cafeteriaOpen, Boolean gpaOpen,
        @Size(max=120, message="Forum title is limited to 120 characters / 论坛主标题最多 120 个字符") String forumTitle,
        @Size(max=240, message="Forum subtitle is limited to 240 characters / 论坛副标题最多 240 个字符") String forumSubtitle,
        @Size(max=120, message="Melody title is limited to 120 characters / 点歌台主标题最多 120 个字符") String melodyTitle,
        @Size(max=240, message="Melody subtitle is limited to 240 characters / 点歌台副标题最多 240 个字符") String melodySubtitle,
        @Size(max=120, message="Volunteer title is limited to 120 characters / 志愿主标题最多 120 个字符") String volunteerTitle,
        @Size(max=240, message="Volunteer subtitle is limited to 240 characters / 志愿副标题最多 240 个字符") String volunteerSubtitle,
        @Size(max=120, message="GPA title is limited to 120 characters / GPA 主标题最多 120 个字符") String gpaTitle,
        @Size(max=240, message="GPA subtitle is limited to 240 characters / GPA 副标题最多 240 个字符") String gpaSubtitle,
        @Pattern(regexp="LIGHT|DARK|CHRISTMAS|SPRING_FESTIVAL|SPRING_EQUINOX", message="Unsupported website skin / 不支持的皮肤") String siteSkin,
        @Positive(message="Graduation hours must be positive / 毕业志愿时长必须大于 0") @Max(value=1000, message="Graduation hours cannot exceed 1000 / 毕业志愿时长不能超过 1000 小时") Double volunteerGraduationHours) {
    }
}
