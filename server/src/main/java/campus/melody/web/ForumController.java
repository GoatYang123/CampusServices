package campus.melody.web;

import campus.melody.service.ForumModeratorService;
import campus.melody.service.ForumService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/forum")
public class ForumController {
    private final ForumService forum;
    private final ForumModeratorService moderators;

    public ForumController(ForumService forum, ForumModeratorService moderators) {
        this.forum = forum;
        this.moderators = moderators;
    }

    @GetMapping("/posts")
    public Map<String, Object> list(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(forum.list(student.hash()));
    }

    @PostMapping("/posts")
    public Map<String, Object> create(@Valid @RequestBody CreatePostRequest body, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(forum.create(student.hash(), student.name(), body.content()));
    }

    @PostMapping("/posts/{id}/like")
    public Map<String, Object> like(@PathVariable long id, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(forum.toggleLike(id, student.hash()));
    }

    @GetMapping("/posts/{id}/comments")
    public Map<String, Object> comments(@PathVariable long id, HttpSession session) {
        AuthSupport.requireStudent(session);
        return ApiResponse.ok(forum.comments(id));
    }

    @PostMapping("/posts/{id}/comments")
    public Map<String, Object> comment(@PathVariable long id, @Valid @RequestBody CommentRequest body,
                                       HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(forum.comment(id, student.hash(), student.name(), body.content()));
    }

    @PostMapping("/posts/{id}/repost")
    public Map<String, Object> repost(@PathVariable long id, @Valid @RequestBody RepostRequest body,
                                      HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(forum.repost(id, student.hash(), student.name(), body.content()));
    }

    @GetMapping("/moderation/queue")
    public Map<String, Object> moderationQueue(HttpSession session) {
        AuthSupport.StudentIdentity student = requireModerator(session);
        return ApiResponse.ok(forum.pendingReview(student.hash()));
    }

    @PatchMapping("/moderation/posts/{id}")
    public Map<String, Object> review(@PathVariable long id,
                                      @Valid @RequestBody ModerationRequest body,
                                      HttpSession session) {
        AuthSupport.StudentIdentity student = requireModerator(session);
        return ApiResponse.ok(forum.review(id, student.hash(), student.name(), body.decision(), body.reason()));
    }

    @DeleteMapping("/moderation/posts/{id}")
    public Map<String, Object> delete(@PathVariable long id, HttpSession session) {
        AuthSupport.StudentIdentity student = requireModerator(session);
        forum.delete(id, student.name());
        return ApiResponse.ok(Map.of("id", id, "deleted", true));
    }

    private AuthSupport.StudentIdentity requireModerator(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        moderators.requireModerator(student.hash());
        return student;
    }

    public record CreatePostRequest(
            @NotBlank(message = "Write something before posting / 帖子内容不能为空")
            @Size(max = 2000, message = "Posts are limited to 2000 characters / 帖子最多 2000 个字符")
            String content) {
    }

    public record CommentRequest(
            @NotBlank(message = "Write a comment first / 评论内容不能为空")
            @Size(max = 500, message = "Comments are limited to 500 characters / 评论最多 500 个字符")
            String content) {
    }

    public record RepostRequest(
            @Size(max = 500, message = "Repost messages are limited to 500 characters / 转发留言最多 500 个字符")
            String content) {
    }

    public record ModerationRequest(
            @NotBlank(message = "Moderation decision is required / 请选择审核决定") String decision,
            @Size(max = 500, message = "Moderation reason is limited to 500 characters / 审核理由最多 500 个字符")
            String reason) {
    }
}
