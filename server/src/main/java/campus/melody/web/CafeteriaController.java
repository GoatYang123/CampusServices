package campus.melody.web;

import campus.melody.service.CafeteriaService;
import campus.melody.service.ForumModeratorService;
import campus.melody.service.MediaStorageService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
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
import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/cafeteria")
public class CafeteriaController {
    private final CafeteriaService cafeteria;
    private final MediaStorageService media;
    private final ForumModeratorService moderators;

    public CafeteriaController(CafeteriaService cafeteria, MediaStorageService media, ForumModeratorService moderators) {
        this.cafeteria = cafeteria;
        this.media = media;
        this.moderators = moderators;
    }

    @GetMapping("/menu")
    public Map<String, Object> menu(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(cafeteria.menu(date));
    }

    @GetMapping("/week")
    public Map<String, Object> week(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(cafeteria.week(date));
    }

    @GetMapping("/phrases")
    public Map<String, Object> phrases() {
        return ApiResponse.ok(cafeteria.phrases());
    }

    @PostMapping(value = "/dishes/{dishId}/photos", consumes = "multipart/form-data")
    public Map<String, Object> uploadPhoto(@PathVariable long dishId,
                                           @RequestParam("image") MultipartFile image,
                                           HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        MediaStorageService.StoredMedia stored = media.storeCafeteriaImage(image);
        try {
            return ApiResponse.ok(cafeteria.uploadPhoto(dishId, student.hash(), student.name(),
                    stored.fileName(), stored.mime(), image.getBytes()));
        } catch (IOException ex) {
            media.discardCafeteriaMedia(stored.fileName());
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Could not read the uploaded image / 无法读取上传图片");
        } catch (RuntimeException ex) {
            media.discardCafeteriaMedia(stored.fileName());
            throw ex;
        }
    }

    @PostMapping("/dishes/{dishId}/comments")
    public Map<String, Object> comment(@PathVariable long dishId, @Valid @RequestBody CommentRequest request,
                                       HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(cafeteria.comment(dishId, student.hash(), student.name(), request.content()));
    }

    @GetMapping("/moderation/queue")
    public Map<String, Object> moderationQueue(HttpSession session) {
        requireModerator(session);
        return ApiResponse.ok(cafeteria.pendingReview());
    }

    @PatchMapping("/moderation/{kind}/{id}")
    public Map<String, Object> review(@PathVariable String kind, @PathVariable long id,
                                      @Valid @RequestBody ModerationRequest request, HttpSession session) {
        AuthSupport.StudentIdentity moderator = requireModerator(session);
        cafeteria.review(kind, id, request.decision(), request.reason(), moderator.name());
        return ApiResponse.ok(Map.of("id", id, "kind", kind.toUpperCase(), "moderationStatus", request.decision().toUpperCase()));
    }

    private AuthSupport.StudentIdentity requireModerator(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        if (session.getAttribute("TEACHER_NAME") == null) moderators.requireModerator(student.hash());
        return student;
    }

    public record CommentRequest(
            @NotBlank(message = "Comment is required / 请输入评价")
            @Size(max = 200, message = "Comments are limited to 200 characters / 评价最多 200 个字符") String content) {}

    public record ModerationRequest(
            @NotBlank(message = "Moderation decision is required / 请选择审核决定") String decision,
            @Size(max = 500, message = "Moderation reason is limited to 500 characters / 审核原因最多 500 个字符") String reason) {}
}
