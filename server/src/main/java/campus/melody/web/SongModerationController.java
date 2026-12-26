package campus.melody.web;

import campus.melody.model.AppSettings;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.service.ForumModeratorService;
import campus.melody.service.SongSemester;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/song-moderation")
public class SongModerationController {
    private final SongRepository songs;
    private final SettingsRepository settings;
    private final ForumModeratorService moderators;
    private final OperationLogRepository logs;

    public SongModerationController(SongRepository songs, SettingsRepository settings,
            ForumModeratorService moderators, OperationLogRepository logs) {
        this.songs = songs;
        this.settings = settings;
        this.moderators = moderators;
        this.logs = logs;
    }

    private String requireSongModerator(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        moderators.requireSongModerator(session);
        return student.name();
    }

    @GetMapping("/policy")
    public Map<String, Object> policy(HttpSession session) {
        requireSongModerator(session);
        return ApiResponse.ok(policyView(settings.get(), 0));
    }

    @PatchMapping("/policy")
    @Transactional
    public Map<String, Object> updatePolicy(@RequestBody PolicyRequest request, HttpSession session) {
        String moderator = requireSongModerator(session);
        AppSettings current = settings.get();
        boolean reviewRequired = request.reviewRequired() == null
                ? current.songReviewRequired() : request.reviewRequired();
        int limit = request.semesterRequestLimit() == null
                ? current.semesterRequestLimit() : request.semesterRequestLimit();
        if (limit < 1 || limit > 1000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "每学期每人点歌额度必须为 1–1000 首");
        }
        settings.updateSongPolicy(reviewRequired, limit);
        int autoApproved = reviewRequired ? 0 : songs.approveAllPending();
        logs.add(moderator, "更新点歌审核政策",
                (reviewRequired ? "需要审核" : "免审核") + " · 每学期每人 " + limit + " 首 · 自动通过 " + autoApproved + " 首");
        return ApiResponse.ok(policyView(settings.get(), autoApproved));
    }

    private static Map<String, Object> policyView(AppSettings current, int autoApprovedCount) {
        SongSemester semester = SongSemester.current();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reviewRequired", current.songReviewRequired());
        data.put("semesterRequestLimit", current.semesterRequestLimit());
        data.put("semesterKey", semester.key());
        data.put("semesterLabel", semester.label());
        data.put("autoApprovedCount", autoApprovedCount);
        return data;
    }

    @GetMapping("/songs")
    public Map<String, Object> songs(@RequestParam(defaultValue = "review") String filter,
            @RequestParam(required = false) String query, HttpSession session) {
        requireSongModerator(session);
        if (!List.of("all", "review", "pending", "played", "rejected").contains(filter)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的歌曲筛选方式");
        }
        if (query != null && query.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "搜索关键词最多 80 个字符");
        }
        return ApiResponse.ok(songs.findAdmin(filter, query).stream().map(SongDto::adminView).toList());
    }

    @PatchMapping("/songs/{id}/review")
    public Map<String, Object> review(@PathVariable long id, @Valid @RequestBody ReviewRequest request,
            HttpSession session) {
        String moderator = requireSongModerator(session);
        String status = request.status().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED").contains(status)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的审核状态");
        }
        if (!songs.setReviewStatus(id, status, moderator)) {
            throw new BusinessException(HttpStatus.CONFLICT, "已播放歌曲不能重新审核");
        }
        logs.add(moderator, status.equals("APPROVED") ? "审核通过 / Approved" : "审核拒绝 / Rejected", "点歌 #" + id);
        return ApiResponse.ok(Map.of("id", id, "reviewStatus", status, "reviewedBy", moderator));
    }

    @PatchMapping("/songs/{id}/played")
    public Map<String, Object> played(@PathVariable long id, @Valid @RequestBody PlayedRequest request,
            HttpSession session) {
        String moderator = requireSongModerator(session);
        if (!songs.setPlayed(id, request.played())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "只有审核通过的歌曲才能修改播放状态");
        }
        logs.add(moderator, request.played() ? "标记已播放 / Marked played" : "恢复待播放 / Returned to Up Next", "点歌 #" + id);
        return ApiResponse.ok(Map.of("id", id, "played", request.played()));
    }

    @DeleteMapping("/songs/{id}")
    public Map<String, Object> delete(@PathVariable long id, HttpSession session) {
        String moderator = requireSongModerator(session);
        if (!songs.delete(id)) throw new BusinessException(HttpStatus.NOT_FOUND, "未找到该点歌记录");
        logs.add(moderator, "删除点歌 / Deleted request", "点歌 #" + id);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @PostMapping("/songs/bulk")
    public Map<String, Object> bulk(@Valid @RequestBody BulkSongsRequest request, HttpSession session) {
        String moderator = requireSongModerator(session);
        String action = request.action() == null ? "" : request.action().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVE", "REJECT", "DELETE").contains(action)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的歌曲批量操作");
        }
        if (request.ids() == null || request.ids().isEmpty() || request.ids().size() > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请选择 1–100 首歌曲");
        }
        Set<Long> ids = new LinkedHashSet<>(request.ids());
        if (ids.contains(null)) throw new BusinessException(HttpStatus.BAD_REQUEST, "歌曲编号不能为空");
        int updated = 0;
        for (long id : ids) {
            boolean changed = switch (action) {
                case "APPROVE" -> songs.setReviewStatus(id, "APPROVED", moderator);
                case "REJECT" -> songs.setReviewStatus(id, "REJECTED", moderator);
                default -> songs.delete(id);
            };
            if (changed) updated++;
        }
        logs.add(moderator, "批量歌曲操作 / Bulk song action", action + " · " + updated + " songs");
        return ApiResponse.ok(Map.of("action", action, "requested", ids.size(), "updated", updated));
    }

    public record PolicyRequest(Boolean reviewRequired, Integer semesterRequestLimit) {
    }

    public record ReviewRequest(@NotBlank String status) {
    }

    public record PlayedRequest(@NotNull Boolean played) {
    }

    public record BulkSongsRequest(List<Long> ids, String action) {
    }
}
