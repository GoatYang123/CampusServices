/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.dao.DuplicateKeyException
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 *  org.springframework.transaction.annotation.Transactional
 */
package campus.melody.service;

import campus.melody.model.ForumComment;
import campus.melody.model.ForumPost;
import campus.melody.repository.ForumRepository;
import campus.melody.repository.OperationLogRepository;
import campus.melody.service.ForumAiModerator;
import campus.melody.web.BusinessException;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ForumService {
    public static final String PENDING_REVIEW = "PENDING_REVIEW";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    private final ForumRepository forum;
    private final OperationLogRepository logs;
    private final ForumAiModerator aiModerator;

    public ForumService(ForumRepository forumRepository, OperationLogRepository operationLogRepository, ForumAiModerator forumAiModerator) {
        this.forum = forumRepository;
        this.logs = operationLogRepository;
        this.aiModerator = forumAiModerator;
    }

    public List<ForumPost> list(String string) {
        return this.forum.findAll(string);
    }

    public ForumPost get(long l, String string) {
        return this.forum.findById(l, string).orElseThrow(this::notFound);
    }

    public ForumPost create(String string, String string2, String string3, String string4, String string5, String string6, String string7) {
        boolean bl;
        String string8 = string3 == null ? "" : string3.strip();
        boolean bl2 = string4 != null && !string4.isBlank();
        boolean bl3 = bl = string6 != null && !string6.isBlank();
        if (bl2 && bl) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose either one image or one video / \u8bf7\u53ea\u9009\u62e9\u4e00\u5f20\u56fe\u7247\u6216\u4e00\u4e2a\u89c6\u9891");
        }
        if (string8.isEmpty() && !bl2 && !bl) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Write something or add media / \u8bf7\u586b\u5199\u5e16\u5b50\u5185\u5bb9\u6216\u6dfb\u52a0\u56fe\u7247\u3001\u89c6\u9891");
        }
        long l = this.forum.insertPost(string, string2, string8, null, string4, string5, string6, string7);
        this.logs.add(string2, "\u63d0\u4ea4\u8bba\u575b\u5e16\u5b50\u5ba1\u6838", "#" + l);
        if (bl) {
            String string9 = "Video posts go directly to student moderators without AI review / \u89c6\u9891\u5e16\u5b50\u4e0d\u7ecf AI \u5ba1\u6838\uff0c\u76f4\u63a5\u9001\u4ea4\u5b66\u751f\u5ba1\u6838\u5458";
            this.forum.updateModeration(l, PENDING_REVIEW, string9, null, "HUMAN_REQUIRED", "Pending student review");
            this.logs.add(string2, "\u89c6\u9891\u5e16\u5b50\u76f4\u63a5\u8f6c\u5b66\u751f\u5ba1\u6838\u5458", "#" + l);
            return this.get(l, string);
        }
        if (bl2) {
            String string10 = "Image posts require human review / \u56fe\u7247\u5e16\u5b50\u9700\u7531\u5b66\u751f\u5ba1\u6838\u5458\u4eba\u5de5\u5ba1\u6838";
            this.forum.updateModeration(l, PENDING_REVIEW, string10, null, "HUMAN_REQUIRED", "Pending student review");
            this.logs.add(string2, "\u56fe\u7247\u5e16\u5b50\u8f6c\u4eba\u5de5\u5ba1\u6838", "#" + l);
            return this.get(l, string);
        }
        return this.applyAiModeration(l, string, string2, string8);
    }

    @Transactional
    public LikeResult toggleLike(long l, String string) {
        boolean bl;
        this.requirePost(l);
        if (this.forum.likeExists(l, string)) {
            this.forum.removeLike(l, string);
            bl = false;
        } else {
            try {
                this.forum.addLike(l, string);
                bl = true;
            }
            catch (DuplicateKeyException duplicateKeyException) {
                bl = true;
            }
        }
        return new LikeResult(l, this.forum.countLikes(l), bl);
    }

    public List<ForumComment> comments(long l) {
        this.requirePost(l);
        return this.forum.findComments(l);
    }

    @Transactional
    public ForumComment comment(long l, String string, String string2, String string3) {
        this.requirePost(l);
        ForumComment forumComment = this.forum.insertComment(l, string, string2, string3.strip());
        this.logs.add(string2, "\u8bc4\u8bba\u8bba\u575b\u5e16\u5b50", "#" + l);
        return forumComment;
    }

    public ForumPost repost(long l, String string, String string2, String string3) {
        long l2 = this.forum.findRepostRootId(l).orElseThrow(this::notFound);
        String string4 = string3 == null ? "" : string3.strip();
        long l3 = this.forum.insertPost(string, string2, string4, l2, null, null, null, null);
        this.logs.add(string2, "\u63d0\u4ea4\u8bba\u575b\u8f6c\u53d1\u5ba1\u6838", "#" + l2 + " -> #" + l3);
        String string5 = string4.isEmpty() ? "Repost of an already approved campus forum post without an added message." : string4;
        return this.applyAiModeration(l3, string, string2, string5);
    }

    public List<ForumPost> pendingReview(String string) {
        return this.forum.findPendingReview(string);
    }

    public ForumPost review(long l, String string, String string2, String string3, String string4) {
        ForumPost forumPost = this.get(l, string);
        if (!PENDING_REVIEW.equals(forumPost.moderationStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "This post has already been reviewed / \u8be5\u5e16\u5b50\u5df2\u5b8c\u6210\u5ba1\u6838");
        }
        String string5 = string3.strip().toUpperCase(Locale.ROOT);
        if (!List.of(APPROVED, REJECTED).contains(string5)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported moderation decision / \u4e0d\u652f\u6301\u7684\u5ba1\u6838\u51b3\u5b9a");
        }
        String string6 = string4 == null || string4.isBlank() ? "Reviewed by a student moderator. / \u5b66\u751f\u5ba1\u6838\u5458\u5df2\u5b8c\u6210\u4eba\u5de5\u5ba1\u6838\u3002" : string4.strip();
        this.forum.updateModeration(l, string5, string6, null, "HUMAN", string2);
        this.logs.add(string2, string5.equals(APPROVED) ? "\u4eba\u5de5\u901a\u8fc7\u8bba\u575b\u5e16\u5b50" : "\u4eba\u5de5\u62d2\u7edd\u8bba\u575b\u5e16\u5b50", "#" + l);
        return this.get(l, string);
    }

    public ForumPost pin(long id, String operatorName, boolean pinned) {
        requirePost(id);
        if (!forum.updatePinned(id, pinned, operatorName)) throw notFound();
        logs.add(operatorName, pinned ? "置顶论坛帖子" : "取消置顶论坛帖子", "#" + id);
        return get(id, "");
    }

    public void delete(long l, String string) {
        if (!this.forum.softDelete(l, string)) {
            throw this.notFound();
        }
        this.logs.add(string, "\u5220\u9664\u8bba\u575b\u5e16\u5b50", "#" + l);
    }

    private ForumPost applyAiModeration(long l, String string, String string2, String string3) {
        ForumAiModerator.Decision decision = this.aiModerator.moderate(string3);
        String string4 = switch (decision.decision()) {
            case APPROVE -> APPROVED;
            case REJECT -> REJECTED;
            case REVIEW -> PENDING_REVIEW;
        };
        this.forum.updateModeration(l, string4, decision.reason(), decision.confidence(), decision.model(), "DeepSeek V4.1 Flash");
        this.logs.add(string2, switch (string4) {
            case APPROVED -> "AI \u901a\u8fc7\u8bba\u575b\u5e16\u5b50";
            case REJECTED -> "AI \u62d2\u7edd\u8bba\u575b\u5e16\u5b50";
            default -> "AI \u8f6c\u4eba\u5de5\u5ba1\u6838\u8bba\u575b\u5e16\u5b50";
        }, "#" + l);
        return this.get(l, string);
    }

    private void requirePost(long l) {
        if (!this.forum.exists(l)) {
            throw this.notFound();
        }
    }

    private BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "This forum post is no longer available / \u8be5\u5e16\u5b50\u4e0d\u5b58\u5728\u3001\u672a\u516c\u5f00\u6216\u5df2\u5220\u9664");
    }

    public record LikeResult(long postId, long likes, boolean liked) {
    }
}
