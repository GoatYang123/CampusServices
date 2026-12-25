/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  jakarta.validation.Valid
 *  jakarta.validation.constraints.NotBlank
 *  jakarta.validation.constraints.Size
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

import campus.melody.service.ForumModeratorService;
import campus.melody.service.ForumService;
import campus.melody.service.MediaStorageService;
import campus.melody.service.DeploymentPrivileges;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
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
@RequestMapping(value={"/api/forum"})
public class ForumController {
    private final ForumService forum;
    private final ForumModeratorService moderators;
    private final MediaStorageService media;
    private final DeploymentPrivileges privileges;

    public ForumController(ForumService forumService, ForumModeratorService forumModeratorService, MediaStorageService mediaStorageService, DeploymentPrivileges deploymentPrivileges) {
        this.forum = forumService;
        this.moderators = forumModeratorService;
        this.media = mediaStorageService;
        this.privileges = deploymentPrivileges;
    }

    @GetMapping(value={"/posts"})
    public Map<String, Object> list(HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.optionalStudent(httpSession);
        return ApiResponse.ok(this.forum.list(studentIdentity == null ? "" : studentIdentity.hash()));
    }

    @PostMapping(value={"/posts"}, consumes={"multipart/form-data"})
    public Map<String, Object> create(@RequestParam(name="content", required=false, defaultValue="") String string, @RequestParam(name="image", required=false) MultipartFile multipartFile, @RequestParam(name="video", required=false) MultipartFile multipartFile2, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        if (string.length() > 2000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Posts are limited to 2000 characters / \u5e16\u5b50\u6700\u591a 2000 \u4e2a\u5b57\u7b26");
        }
        if (multipartFile != null && multipartFile2 != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose either one image or one video / \u8bf7\u53ea\u9009\u62e9\u4e00\u5f20\u56fe\u7247\u6216\u4e00\u4e2a\u89c6\u9891");
        }
        if (multipartFile2 != null && httpSession.getAttribute("TEACHER_NAME") == null) {
            this.moderators.requireVideoUploader(studentIdentity.hash());
        }
        MediaStorageService.StoredMedia storedMedia = multipartFile == null ? null : this.media.storeForumImage(multipartFile);
        MediaStorageService.StoredMedia storedMedia2 = null;
        try {
            storedMedia2 = multipartFile2 == null ? null : this.media.storeForumVideo(multipartFile2);
            return ApiResponse.ok(this.forum.create(studentIdentity.hash(), studentIdentity.name(), string, storedMedia == null ? null : storedMedia.fileName(), storedMedia == null ? null : storedMedia.mime(), storedMedia2 == null ? null : storedMedia2.fileName(), storedMedia2 == null ? null : storedMedia2.mime()));
        }
        catch (RuntimeException runtimeException) {
            if (storedMedia != null) {
                this.media.discardForumMedia(storedMedia.fileName());
            }
            if (storedMedia2 != null) {
                this.media.discardForumMedia(storedMedia2.fileName());
            }
            throw runtimeException;
        }
    }

    @PostMapping(value={"/posts/{id}/like"})
    public Map<String, Object> like(@PathVariable("id") long l, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        return ApiResponse.ok(this.forum.toggleLike(l, studentIdentity.hash()));
    }

    @GetMapping(value={"/posts/{id}/comments"})
    public Map<String, Object> comments(@PathVariable("id") long l, HttpSession httpSession) {
        return ApiResponse.ok(this.forum.comments(l));
    }

    @PostMapping(value={"/posts/{id}/comments"})
    public Map<String, Object> comment(@PathVariable("id") long l, @Valid @RequestBody CommentRequest commentRequest, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        return ApiResponse.ok(this.forum.comment(l, studentIdentity.hash(), studentIdentity.name(), commentRequest.content()));
    }

    @PostMapping(value={"/posts/{id}/repost"})
    public Map<String, Object> repost(@PathVariable("id") long l, @Valid @RequestBody RepostRequest repostRequest, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        return ApiResponse.ok(this.forum.repost(l, studentIdentity.hash(), studentIdentity.name(), repostRequest.content()));
    }

    @PatchMapping(value={"/posts/{id}/pin"})
    public Map<String, Object> pin(@PathVariable("id") long id, @Valid @RequestBody PinRequest request, HttpSession session) {
        AuthSupport.StudentIdentity operator = requireForumPinOperator(session);
        return ApiResponse.ok(this.forum.pin(id, operator.name(), request.pinned()));
    }

    @GetMapping(value={"/moderation/queue"})
    public Map<String, Object> moderationQueue(HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = this.requireModerator(httpSession);
        return ApiResponse.ok(this.forum.pendingReview(studentIdentity.hash()));
    }

    @PatchMapping(value={"/moderation/posts/{id}"})
    public Map<String, Object> review(@PathVariable("id") long l, @Valid @RequestBody ModerationRequest moderationRequest, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = this.requireModerator(httpSession);
        return ApiResponse.ok(this.forum.review(l, studentIdentity.hash(), studentIdentity.name(), moderationRequest.decision(), moderationRequest.reason()));
    }

    @DeleteMapping(value={"/moderation/posts/{id}"})
    public Map<String, Object> delete(@PathVariable("id") long l, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = this.requireModerator(httpSession);
        this.forum.delete(l, studentIdentity.name());
        return ApiResponse.ok(Map.of("id", l, "deleted", true));
    }

    private AuthSupport.StudentIdentity requireForumPinOperator(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        // 置顶维护人员由服务器私密环境配置，与论坛审核员权限相互独立。
        if (!this.privileges.canPinForum(student.name())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only designated operators can pin posts / 仅指定维护人员可以置顶帖子");
        }
        return student;
    }

    private AuthSupport.StudentIdentity requireModerator(HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        // 教师默认拥有学生审核员权限，其他学生仍需单独授权。
        if (httpSession.getAttribute("TEACHER_NAME") == null) {
            this.moderators.requireModerator(studentIdentity.hash());
        }
        return studentIdentity;
    }

    public record PinRequest(@NotNull(message="Pinned state is required / 请指定置顶状态") Boolean pinned) {
    }

    public record CommentRequest(@NotBlank(message="Write a comment first / \u8bf4\u8bba\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=500, message="Comments are limited to 500 characters / \u8bc4\u8bba\u6700\u591a 500 \u4e2a\u5b57\u7b26") @NotBlank(message="Write a comment first / \u8bf4\u8bba\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a") @Size(max=500, message="Comments are limited to 500 characters / \u8bc4\u8bba\u6700\u591a 500 \u4e2a\u5b57\u7b26") String content) {
    }

    public record RepostRequest(@Size(max=500, message="Repost messages are limited to 500 characters / \u8f6c\u53d1\u7559\u8a00\u6700\u591a 500 \u4e2a\u5b57\u7b26") @Size(max=500, message="Repost messages are limited to 500 characters / \u8f6c\u53d1\u7559\u8a00\u6700\u591a 500 \u4e2a\u5b57\u7b26") String content) {
    }

    public record ModerationRequest(@NotBlank(message="Moderation decision is required / \u8bf7\u9009\u62e9\u5ba1\u6838\u51b3\u5b9a") @NotBlank(message="Moderation decision is required / \u8bf7\u9009\u62e9\u5ba1\u6838\u51b3\u5b9a") String decision, @Size(max=500, message="Moderation reason is limited to 500 characters / \u5ba1\u6838\u7406\u7531\u6700\u591a 500 \u4e2a\u5b57\u7b26") @Size(max=500, message="Moderation reason is limited to 500 characters / \u5ba1\u6838\u7406\u7531\u6700\u591a 500 \u4e2a\u5b57\u7b26") String reason) {
    }
}
