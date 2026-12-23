/*
 * Decompiled with CFR 0.152.
 */
package campus.melody.model;

import java.time.Instant;

public record ForumPost(long id, String authorName, String content, long likes, long comments, long reposts, boolean likedByMe, Instant createdAt, OriginalPost originalPost, String moderationStatus, String moderationReason, Double moderationConfidence, String moderationModel, Instant moderatedAt, String moderatedBy, String imageUrl, String videoUrl, String authorAvatarUrl, boolean pinned, Instant pinnedAt) {

    public record OriginalPost(long id, String authorName, String content, Instant createdAt, String imageUrl, String videoUrl, String authorAvatarUrl) {
    }
}
