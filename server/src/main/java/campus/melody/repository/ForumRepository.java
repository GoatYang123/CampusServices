package campus.melody.repository;

import campus.melody.model.ForumComment;
import campus.melody.model.ForumPost;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

@Repository
public class ForumRepository {
    private static final String POST_SELECT = """
            SELECT p.id, p.author_name, p.content, p.original_post_id, p.created_at,
                   CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'
                        THEN op.author_name ELSE 'Moderator / 审核员' END AS original_author_name,
                   CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'
                        THEN op.content ELSE 'This post was removed or is no longer public. / 原帖已删除或不再公开。' END AS original_content,
                   op.created_at AS original_created_at,
                   p.moderation_status, p.moderation_reason, p.moderation_confidence,
                   p.moderation_model, p.moderated_at, p.moderated_by,
                   (SELECT COUNT(*) FROM forum_post_likes l WHERE l.post_id = p.id) AS like_count,
                   (SELECT COUNT(*) FROM forum_comments c WHERE c.post_id = p.id) AS comment_count,
                   (SELECT COUNT(*) FROM forum_posts r WHERE r.original_post_id = p.id
                        AND r.deleted = FALSE AND r.moderation_status = 'APPROVED') AS repost_count,
                   EXISTS(SELECT 1 FROM forum_post_likes mine
                          WHERE mine.post_id = p.id AND mine.student_hash = :currentHash) AS liked_by_me
            FROM forum_posts p
            LEFT JOIN forum_posts op ON op.id = p.original_post_id
            """;

    private static final RowMapper<ForumPost> POST_MAPPER = (rs, rowNum) -> {
        Long originalId = rs.getObject("original_post_id", Long.class);
        ForumPost.OriginalPost original = originalId == null ? null : new ForumPost.OriginalPost(
                originalId,
                rs.getString("original_author_name"),
                rs.getString("original_content"),
                rs.getTimestamp("original_created_at").toInstant());
        Timestamp moderatedAt = rs.getTimestamp("moderated_at");
        return new ForumPost(
                rs.getLong("id"),
                rs.getString("author_name"),
                rs.getString("content"),
                rs.getLong("like_count"),
                rs.getLong("comment_count"),
                rs.getLong("repost_count"),
                rs.getBoolean("liked_by_me"),
                rs.getTimestamp("created_at").toInstant(),
                original,
                rs.getString("moderation_status"),
                rs.getString("moderation_reason"),
                rs.getObject("moderation_confidence", Double.class),
                rs.getString("moderation_model"),
                moderatedAt == null ? null : moderatedAt.toInstant(),
                rs.getString("moderated_by"));
    };

    private static final RowMapper<ForumComment> COMMENT_MAPPER = (rs, rowNum) -> new ForumComment(
            rs.getLong("id"),
            rs.getLong("post_id"),
            rs.getString("author_name"),
            rs.getString("content"),
            rs.getTimestamp("created_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public ForumRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ForumPost> findAll(String currentStudentHash) {
        return jdbc.query(POST_SELECT + " WHERE p.deleted = FALSE AND p.moderation_status = 'APPROVED'"
                        + " ORDER BY p.created_at DESC, p.id DESC LIMIT 200",
                Map.of("currentHash", currentStudentHash), POST_MAPPER);
    }

    public Optional<ForumPost> findById(long id, String currentStudentHash) {
        return jdbc.query(POST_SELECT + " WHERE p.id = :id AND p.deleted = FALSE",
                Map.of("id", id, "currentHash", currentStudentHash), POST_MAPPER).stream().findFirst();
    }

    public List<ForumPost> findPendingReview(String currentStudentHash) {
        return jdbc.query(POST_SELECT + " WHERE p.deleted = FALSE AND p.moderation_status = 'PENDING_REVIEW'"
                        + " ORDER BY p.created_at ASC, p.id ASC LIMIT 200",
                Map.of("currentHash", currentStudentHash), POST_MAPPER);
    }

    public OptionalLong findRepostRootId(long id) {
        return jdbc.getJdbcTemplate().query(
                "SELECT id, original_post_id FROM forum_posts"
                        + " WHERE id = ? AND deleted = FALSE AND moderation_status = 'APPROVED'", rs -> {
                    if (!rs.next()) return OptionalLong.empty();
                    Long originalId = rs.getObject("original_post_id", Long.class);
                    return OptionalLong.of(originalId == null ? rs.getLong("id") : originalId);
                }, id);
    }

    public boolean exists(long id) {
        Integer count = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM forum_posts WHERE id = ? AND deleted = FALSE"
                        + " AND moderation_status = 'APPROVED'", Integer.class, id);
        return count != null && count > 0;
    }

    public long insertPost(String studentHash, String authorName, String content, Long originalPostId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("studentHash", studentHash)
                .addValue("authorName", authorName)
                .addValue("content", content)
                .addValue("originalPostId", originalPostId, Types.BIGINT)
                .addValue("createdAt", Timestamp.from(Instant.now()));
        jdbc.update("""
                INSERT INTO forum_posts (student_hash, author_name, content, original_post_id, created_at,
                                         moderation_status, deleted)
                VALUES (:studentHash, :authorName, :content, :originalPostId, :createdAt,
                        'PENDING_REVIEW', FALSE)
                """, params, keyHolder, new String[]{"id"});
        return requiredKey(keyHolder);
    }

    public void updateModeration(long id, String status, String reason, Double confidence,
                                 String model, String moderatedBy) {
        jdbc.getJdbcTemplate().update("""
                UPDATE forum_posts SET moderation_status = ?, moderation_reason = ?,
                    moderation_confidence = ?, moderation_model = ?, moderated_at = ?, moderated_by = ?
                WHERE id = ? AND deleted = FALSE
                """, status, reason, confidence, model, Timestamp.from(Instant.now()), moderatedBy, id);
    }

    public boolean softDelete(long id, String deletedBy) {
        return jdbc.getJdbcTemplate().update("""
                UPDATE forum_posts SET deleted = TRUE, deleted_at = ?, deleted_by = ?
                WHERE id = ? AND deleted = FALSE
                """, Timestamp.from(Instant.now()), deletedBy, id) > 0;
    }

    public boolean likeExists(long postId, String studentHash) {
        Integer count = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM forum_post_likes WHERE post_id = ? AND student_hash = ?",
                Integer.class, postId, studentHash);
        return count != null && count > 0;
    }

    public void addLike(long postId, String studentHash) {
        jdbc.getJdbcTemplate().update(
                "INSERT INTO forum_post_likes (post_id, student_hash, created_at) VALUES (?, ?, ?)",
                postId, studentHash, Timestamp.from(Instant.now()));
    }

    public void removeLike(long postId, String studentHash) {
        jdbc.getJdbcTemplate().update(
                "DELETE FROM forum_post_likes WHERE post_id = ? AND student_hash = ?", postId, studentHash);
    }

    public long countLikes(long postId) {
        Long count = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM forum_post_likes WHERE post_id = ?", Long.class, postId);
        return count == null ? 0 : count;
    }

    public ForumComment insertComment(long postId, String studentHash, String authorName, String content) {
        Instant createdAt = Instant.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("postId", postId)
                .addValue("studentHash", studentHash)
                .addValue("authorName", authorName)
                .addValue("content", content)
                .addValue("createdAt", Timestamp.from(createdAt));
        jdbc.update("""
                INSERT INTO forum_comments (post_id, student_hash, author_name, content, created_at)
                VALUES (:postId, :studentHash, :authorName, :content, :createdAt)
                """, params, keyHolder, new String[]{"id"});
        return new ForumComment(requiredKey(keyHolder), postId, authorName, content, createdAt);
    }

    public List<ForumComment> findComments(long postId) {
        return jdbc.getJdbcTemplate().query("""
                SELECT id, post_id, author_name, content, created_at
                FROM forum_comments WHERE post_id = ? ORDER BY created_at ASC, id ASC LIMIT 500
                """, COMMENT_MAPPER, postId);
    }

    private long requiredKey(KeyHolder keyHolder) {
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a forum post ID / 数据库未返回帖子编号");
        }
        return key.longValue();
    }
}
