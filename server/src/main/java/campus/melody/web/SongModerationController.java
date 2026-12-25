package campus.melody.web;

import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SongRepository;
import campus.melody.service.ForumModeratorService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

@RestController
@RequestMapping("/api/song-moderation")
public class SongModerationController {
    private final SongRepository songs;
    private final ForumModeratorService moderators;
    private final OperationLogRepository logs;

    public SongModerationController(SongRepository songRepository, ForumModeratorService forumModeratorService,
            OperationLogRepository operationLogRepository) {
        this.songs = songRepository;
        this.moderators = forumModeratorService;
        this.logs = operationLogRepository;
    }

    // 点歌审核与管理员后台分离：学生需要独立授权，教师默认放行。
    private String requireSongModerator(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        this.moderators.requireSongModerator(session);
        return student.name();
    }

    @GetMapping("/songs")
    public Map<String, Object> songs(@RequestParam(name = "filter", defaultValue = "review") String filter,
            @RequestParam(name = "query", required = false) String query, HttpSession session) {
        this.requireSongModerator(session);
        if (!List.of("all", "review", "pending", "played", "rejected").contains(filter)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的歌曲筛选方式");
        }
        if (query != null && query.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "搜索关键词最多 80 个字符");
        }
        return ApiResponse.ok(this.songs.findAdmin(filter, query).stream().map(SongDto::adminView).toList());
    }

    @PatchMapping("/songs/{id}/review")
    public Map<String, Object> review(@PathVariable long id, @Valid @RequestBody ReviewRequest request,
            HttpSession session) {
        String moderator = this.requireSongModerator(session);
        String status = request.status().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED").contains(status)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的审核状态");
        }
        if (!this.songs.setReviewStatus(id, status, moderator)) {
            throw new BusinessException(HttpStatus.CONFLICT, "已播放歌曲不能重新审核");
        }
        this.logs.add(moderator, status.equals("APPROVED") ? "审核通过 / Approved" : "审核拒绝 / Rejected", "点歌 #" + id);
        return ApiResponse.ok(Map.of("id", id, "reviewStatus", status));
    }

    @PatchMapping("/songs/{id}/played")
    public Map<String, Object> played(@PathVariable long id, @Valid @RequestBody PlayedRequest request,
            HttpSession session) {
        String moderator = this.requireSongModerator(session);
        if (!this.songs.setPlayed(id, request.played())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "只有审核通过的歌曲才能修改播放状态");
        }
        this.logs.add(moderator, request.played() ? "标记已播放 / Marked played" : "恢复待播放 / Returned to Up Next", "点歌 #" + id);
        return ApiResponse.ok(Map.of("id", id, "played", request.played()));
    }

    @DeleteMapping("/songs/{id}")
    public Map<String, Object> delete(@PathVariable long id, HttpSession session) {
        String moderator = this.requireSongModerator(session);
        if (!this.songs.delete(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "未找到该点歌记录");
        }
        this.logs.add(moderator, "删除点歌 / Deleted request", "点歌 #" + id);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @PostMapping("/songs/bulk")
    public Map<String, Object> bulk(@Valid @RequestBody BulkSongsRequest request, HttpSession session) {
        String moderator = this.requireSongModerator(session);
        String action = request.action() == null ? "" : request.action().strip().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVE", "REJECT", "DELETE").contains(action)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的歌曲批量操作");
        }
        if (request.ids() == null || request.ids().isEmpty() || request.ids().size() > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请选择 1–100 首歌曲");
        }
        Set<Long> ids = new LinkedHashSet<>(request.ids());
        if (ids.contains(null)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "歌曲编号不能为空");
        }
        int updated = 0;
        for (long id : ids) {
            boolean changed = switch (action) {
                case "APPROVE" -> this.songs.setReviewStatus(id, "APPROVED", moderator);
                case "REJECT" -> this.songs.setReviewStatus(id, "REJECTED", moderator);
                default -> this.songs.delete(id);
            };
            if (changed) updated++;
        }
        this.logs.add(moderator, "批量歌曲操作 / Bulk song action", action + " · " + updated + " songs");
        return ApiResponse.ok(Map.of("action", action, "requested", ids.size(), "updated", updated));
    }

    public record ReviewRequest(@NotBlank String status) {
    }

    public record PlayedRequest(@NotNull Boolean played) {
    }

    public record BulkSongsRequest(List<Long> ids, String action) {
    }
}
