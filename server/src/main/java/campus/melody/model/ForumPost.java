package campus.melody.model;

import java.time.Instant;

public record ForumPost(
        long id,
        String authorName,
        String content,
        long likes,
        long comments,
        long reposts,
        boolean likedByMe,
        Instant createdAt,
        OriginalPost originalPost,
        String moderationStatus,
        String moderationReason,
        Double moderationConfidence,
        String moderationModel,
        Instant moderatedAt,
        String moderatedBy
) {
    public record OriginalPost(long id, String authorName, String content, Instant createdAt) {
    }
}
