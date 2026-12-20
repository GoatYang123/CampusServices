/*
 * Decompiled with CFR 0.152.
 */
package campus.melody.model;

import java.time.Instant;

public record ForumComment(long id, long postId, String authorName, String content, Instant createdAt, String authorAvatarUrl) {
}
