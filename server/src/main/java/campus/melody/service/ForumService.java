package campus.melody.service;

import campus.melody.model.ForumComment;
import campus.melody.model.ForumPost;
import campus.melody.repository.ForumRepository;
import campus.melody.repository.OperationLogRepository;
import campus.melody.web.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ForumService {
    public static final String PENDING_REVIEW = "PENDING_REVIEW";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    private final ForumRepository forum;
    private final OperationLogRepository logs;
    private final ForumAiModerator aiModerator;

    public ForumService(ForumRepository forum, OperationLogRepository logs, ForumAiModerator aiModerator) {
        this.forum = forum;
        this.logs = logs;
        this.aiModerator = aiModerator;
    }

    public List<ForumPost> list(String studentHash) {
        return forum.findAll(studentHash);
    }

    public ForumPost get(long postId, String studentHash) {
        return forum.findById(postId, studentHash).orElseThrow(this::notFound);
    }

    public ForumPost create(String studentHash, String authorName, String content) {
        String text = content.strip();
        long id = forum.insertPost(studentHash, authorName, text, null);
        logs.add(authorName, "提交论坛帖子审核", "#" + id);
        return applyAiModeration(id, studentHash, authorName, text);
    }

    @Transactional
    public LikeResult toggleLike(long postId, String studentHash) {
        requirePost(postId);
        boolean liked;
        if (forum.likeExists(postId, studentHash)) {
            forum.removeLike(postId, studentHash);
            liked = false;
        } else {
            try {
                forum.addLike(postId, studentHash);
                liked = true;
            } catch (DuplicateKeyException ex) {
                liked = true;
            }
        }
        return new LikeResult(postId, forum.countLikes(postId), liked);
    }

    public List<ForumComment> comments(long postId) {
        requirePost(postId);
        return forum.findComments(postId);
    }

    @Transactional
    public ForumComment comment(long postId, String studentHash, String authorName, String content) {
        requirePost(postId);
        ForumComment comment = forum.insertComment(postId, studentHash, authorName, content.strip());
        logs.add(authorName, "评论论坛帖子", "#" + postId);
        return comment;
    }

    public ForumPost repost(long postId, String studentHash, String authorName, String content) {
        long rootId = forum.findRepostRootId(postId).orElseThrow(this::notFound);
        String text = content == null ? "" : content.strip();
        long id = forum.insertPost(studentHash, authorName, text, rootId);
        logs.add(authorName, "提交论坛转发审核", "#" + rootId + " -> #" + id);
        String moderationText = text.isEmpty()
                ? "Repost of an already approved campus forum post without an added message."
                : text;
        return applyAiModeration(id, studentHash, authorName, moderationText);
    }

    public List<ForumPost> pendingReview(String studentHash) {
        return forum.findPendingReview(studentHash);
    }

    public ForumPost review(long postId, String studentHash, String moderatorName,
                            String decision, String reason) {
        ForumPost current = get(postId, studentHash);
        if (!PENDING_REVIEW.equals(current.moderationStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "This post has already been reviewed / 该帖子已完成审核");
        }
        String status = decision.strip().toUpperCase(Locale.ROOT);
        if (!List.of(APPROVED, REJECTED).contains(status)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Unsupported moderation decision / 不支持的审核决定");
        }
        String finalReason = reason == null || reason.isBlank()
                ? "Reviewed by a student moderator. / 学生审核员已完成人工审核。"
                : reason.strip();
        forum.updateModeration(postId, status, finalReason, null, "HUMAN", moderatorName);
        logs.add(moderatorName, status.equals(APPROVED) ? "人工通过论坛帖子" : "人工拒绝论坛帖子", "#" + postId);
        return get(postId, studentHash);
    }

    public void delete(long postId, String moderatorName) {
        if (!forum.softDelete(postId, moderatorName)) throw notFound();
        logs.add(moderatorName, "删除论坛帖子", "#" + postId);
    }

    private ForumPost applyAiModeration(long id, String studentHash, String authorName, String moderationText) {
        ForumAiModerator.Decision decision = aiModerator.moderate(moderationText);
        String status = switch (decision.decision()) {
            case APPROVE -> APPROVED;
            case REJECT -> REJECTED;
            case REVIEW -> PENDING_REVIEW;
        };
        forum.updateModeration(id, status, decision.reason(), decision.confidence(),
                decision.model(), "DeepSeek V4.1 Flash");
        logs.add(authorName, switch (status) {
            case APPROVED -> "AI 通过论坛帖子";
            case REJECTED -> "AI 拒绝论坛帖子";
            default -> "AI 转人工审核论坛帖子";
        }, "#" + id);
        return get(id, studentHash);
    }

    private void requirePost(long postId) {
        if (!forum.exists(postId)) throw notFound();
    }

    private BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND,
                "This forum post is no longer available / 该帖子不存在、未公开或已删除");
    }

    public record LikeResult(long postId, long likes, boolean liked) {
    }
}
