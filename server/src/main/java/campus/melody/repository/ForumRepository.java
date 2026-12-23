/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.jdbc.core.RowMapper
 *  org.springframework.jdbc.core.namedparam.MapSqlParameterSource
 *  org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
 *  org.springframework.jdbc.core.namedparam.SqlParameterSource
 *  org.springframework.jdbc.support.GeneratedKeyHolder
 *  org.springframework.jdbc.support.KeyHolder
 *  org.springframework.stereotype.Repository
 */
package campus.melody.repository;

import campus.melody.model.ForumComment;
import campus.melody.model.ForumPost;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class ForumRepository {
    private static final String POST_SELECT = "SELECT p.id, p.author_name, p.content, p.original_post_id, p.created_at, p.pinned, p.pinned_at,\n       p.image_file_name, p.image_mime, p.video_file_name, p.video_mime,\n       (SELECT a.file_name FROM user_avatars a WHERE a.student_hash = p.student_hash) AS author_avatar_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.author_name ELSE 'Moderator / \u5ba1\u6838\u5458' END AS original_author_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.content ELSE 'This post was removed or is no longer public. / \u539f\u5e16\u5df2\u5220\u9664\u6216\u4e0d\u518d\u516c\u5f00\u3002' END AS original_content,\n       op.created_at AS original_created_at,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.image_file_name ELSE NULL END AS original_image_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.video_file_name ELSE NULL END AS original_video_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN (SELECT oa.file_name FROM user_avatars oa WHERE oa.student_hash = op.student_hash)\n            ELSE NULL END AS original_avatar_file_name,\n       p.moderation_status, p.moderation_reason, p.moderation_confidence,\n       p.moderation_model, p.moderated_at, p.moderated_by,\n       (SELECT COUNT(*) FROM forum_post_likes l WHERE l.post_id = p.id) AS like_count,\n       (SELECT COUNT(*) FROM forum_comments c WHERE c.post_id = p.id) AS comment_count,\n       (SELECT COUNT(*) FROM forum_posts r WHERE r.original_post_id = p.id\n            AND r.deleted = FALSE AND r.moderation_status = 'APPROVED') AS repost_count,\n       EXISTS(SELECT 1 FROM forum_post_likes mine\n              WHERE mine.post_id = p.id AND mine.student_hash = :currentHash) AS liked_by_me\nFROM forum_posts p\nLEFT JOIN forum_posts op ON op.id = p.original_post_id\n";
    private static final RowMapper<ForumPost> POST_MAPPER = (resultSet, n) -> {
        Long l = resultSet.getObject("original_post_id", Long.class);
        ForumPost.OriginalPost originalPost = l == null ? null : new ForumPost.OriginalPost(l, resultSet.getString("original_author_name"), resultSet.getString("original_content"), resultSet.getTimestamp("original_created_at").toInstant(), ForumRepository.mediaUrl("forum", resultSet.getString("original_image_file_name")), ForumRepository.mediaUrl("video", resultSet.getString("original_video_file_name")), ForumRepository.mediaUrl("avatar", resultSet.getString("original_avatar_file_name")));
        Timestamp timestamp = resultSet.getTimestamp("moderated_at");
        Timestamp pinnedTimestamp = resultSet.getTimestamp("pinned_at");
        return new ForumPost(resultSet.getLong("id"), resultSet.getString("author_name"), resultSet.getString("content"), resultSet.getLong("like_count"), resultSet.getLong("comment_count"), resultSet.getLong("repost_count"), resultSet.getBoolean("liked_by_me"), resultSet.getTimestamp("created_at").toInstant(), originalPost, resultSet.getString("moderation_status"), resultSet.getString("moderation_reason"), resultSet.getObject("moderation_confidence", Double.class), resultSet.getString("moderation_model"), timestamp == null ? null : timestamp.toInstant(), resultSet.getString("moderated_by"), ForumRepository.mediaUrl("forum", resultSet.getString("image_file_name")), ForumRepository.mediaUrl("video", resultSet.getString("video_file_name")), ForumRepository.mediaUrl("avatar", resultSet.getString("author_avatar_file_name")), resultSet.getBoolean("pinned"), pinnedTimestamp == null ? null : pinnedTimestamp.toInstant());
    };
    private static final RowMapper<ForumComment> COMMENT_MAPPER = (resultSet, n) -> new ForumComment(resultSet.getLong("id"), resultSet.getLong("post_id"), resultSet.getString("author_name"), resultSet.getString("content"), resultSet.getTimestamp("created_at").toInstant(), ForumRepository.mediaUrl("avatar", resultSet.getString("author_avatar_file_name")));
    private final NamedParameterJdbcTemplate jdbc;

    private static String mediaUrl(String string, String string2) {
        return string2 == null || string2.isBlank() ? null : "/api/media/" + string + "/" + string2;
    }

    public ForumRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.jdbc = namedParameterJdbcTemplate;
    }

    private Map<String, String> currentHash(String string) {
        return Map.of("currentHash", string == null ? "" : string);
    }

    public List<ForumPost> findAll(String string) {
        return this.jdbc.query("SELECT p.id, p.author_name, p.content, p.original_post_id, p.created_at, p.pinned, p.pinned_at,\n       p.image_file_name, p.image_mime, p.video_file_name, p.video_mime,\n       (SELECT a.file_name FROM user_avatars a WHERE a.student_hash = p.student_hash) AS author_avatar_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.author_name ELSE 'Moderator / \u5ba1\u6838\u5458' END AS original_author_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.content ELSE 'This post was removed or is no longer public. / \u539f\u5e16\u5df2\u5220\u9664\u6216\u4e0d\u518d\u516c\u5f00\u3002' END AS original_content,\n       op.created_at AS original_created_at,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.image_file_name ELSE NULL END AS original_image_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.video_file_name ELSE NULL END AS original_video_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN (SELECT oa.file_name FROM user_avatars oa WHERE oa.student_hash = op.student_hash)\n            ELSE NULL END AS original_avatar_file_name,\n       p.moderation_status, p.moderation_reason, p.moderation_confidence,\n       p.moderation_model, p.moderated_at, p.moderated_by,\n       (SELECT COUNT(*) FROM forum_post_likes l WHERE l.post_id = p.id) AS like_count,\n       (SELECT COUNT(*) FROM forum_comments c WHERE c.post_id = p.id) AS comment_count,\n       (SELECT COUNT(*) FROM forum_posts r WHERE r.original_post_id = p.id\n            AND r.deleted = FALSE AND r.moderation_status = 'APPROVED') AS repost_count,\n       EXISTS(SELECT 1 FROM forum_post_likes mine\n              WHERE mine.post_id = p.id AND mine.student_hash = :currentHash) AS liked_by_me\nFROM forum_posts p\nLEFT JOIN forum_posts op ON op.id = p.original_post_id\n WHERE p.deleted = FALSE AND p.moderation_status = 'APPROVED' ORDER BY p.pinned DESC, p.pinned_at DESC, p.created_at DESC, p.id DESC LIMIT 200", this.currentHash(string), POST_MAPPER);
    }

    public Optional<ForumPost> findById(long l, String string) {
        MapSqlParameterSource mapSqlParameterSource = new MapSqlParameterSource().addValue("id", (Object)l).addValue("currentHash", (Object)(string == null ? "" : string));
        return this.jdbc.query("SELECT p.id, p.author_name, p.content, p.original_post_id, p.created_at, p.pinned, p.pinned_at,\n       p.image_file_name, p.image_mime, p.video_file_name, p.video_mime,\n       (SELECT a.file_name FROM user_avatars a WHERE a.student_hash = p.student_hash) AS author_avatar_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.author_name ELSE 'Moderator / \u5ba1\u6838\u5458' END AS original_author_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.content ELSE 'This post was removed or is no longer public. / \u539f\u5e16\u5df2\u5220\u9664\u6216\u4e0d\u518d\u516c\u5f00\u3002' END AS original_content,\n       op.created_at AS original_created_at,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.image_file_name ELSE NULL END AS original_image_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.video_file_name ELSE NULL END AS original_video_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN (SELECT oa.file_name FROM user_avatars oa WHERE oa.student_hash = op.student_hash)\n            ELSE NULL END AS original_avatar_file_name,\n       p.moderation_status, p.moderation_reason, p.moderation_confidence,\n       p.moderation_model, p.moderated_at, p.moderated_by,\n       (SELECT COUNT(*) FROM forum_post_likes l WHERE l.post_id = p.id) AS like_count,\n       (SELECT COUNT(*) FROM forum_comments c WHERE c.post_id = p.id) AS comment_count,\n       (SELECT COUNT(*) FROM forum_posts r WHERE r.original_post_id = p.id\n            AND r.deleted = FALSE AND r.moderation_status = 'APPROVED') AS repost_count,\n       EXISTS(SELECT 1 FROM forum_post_likes mine\n              WHERE mine.post_id = p.id AND mine.student_hash = :currentHash) AS liked_by_me\nFROM forum_posts p\nLEFT JOIN forum_posts op ON op.id = p.original_post_id\n WHERE p.id = :id AND p.deleted = FALSE", (SqlParameterSource)mapSqlParameterSource, POST_MAPPER).stream().findFirst();
    }

    public List<ForumPost> findPendingReview(String string) {
        return this.jdbc.query("SELECT p.id, p.author_name, p.content, p.original_post_id, p.created_at, p.pinned, p.pinned_at,\n       p.image_file_name, p.image_mime, p.video_file_name, p.video_mime,\n       (SELECT a.file_name FROM user_avatars a WHERE a.student_hash = p.student_hash) AS author_avatar_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.author_name ELSE 'Moderator / \u5ba1\u6838\u5458' END AS original_author_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.content ELSE 'This post was removed or is no longer public. / \u539f\u5e16\u5df2\u5220\u9664\u6216\u4e0d\u518d\u516c\u5f00\u3002' END AS original_content,\n       op.created_at AS original_created_at,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.image_file_name ELSE NULL END AS original_image_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN op.video_file_name ELSE NULL END AS original_video_file_name,\n       CASE WHEN op.deleted = FALSE AND op.moderation_status = 'APPROVED'\n            THEN (SELECT oa.file_name FROM user_avatars oa WHERE oa.student_hash = op.student_hash)\n            ELSE NULL END AS original_avatar_file_name,\n       p.moderation_status, p.moderation_reason, p.moderation_confidence,\n       p.moderation_model, p.moderated_at, p.moderated_by,\n       (SELECT COUNT(*) FROM forum_post_likes l WHERE l.post_id = p.id) AS like_count,\n       (SELECT COUNT(*) FROM forum_comments c WHERE c.post_id = p.id) AS comment_count,\n       (SELECT COUNT(*) FROM forum_posts r WHERE r.original_post_id = p.id\n            AND r.deleted = FALSE AND r.moderation_status = 'APPROVED') AS repost_count,\n       EXISTS(SELECT 1 FROM forum_post_likes mine\n              WHERE mine.post_id = p.id AND mine.student_hash = :currentHash) AS liked_by_me\nFROM forum_posts p\nLEFT JOIN forum_posts op ON op.id = p.original_post_id\n WHERE p.deleted = FALSE AND p.moderation_status = 'PENDING_REVIEW' ORDER BY p.created_at ASC, p.id ASC LIMIT 200", this.currentHash(string), POST_MAPPER);
    }

    public OptionalLong findRepostRootId(long l) {
        return (OptionalLong)this.jdbc.getJdbcTemplate().query("SELECT id, original_post_id FROM forum_posts WHERE id = ? AND deleted = FALSE AND moderation_status = 'APPROVED'", resultSet -> {
            if (!resultSet.next()) {
                return OptionalLong.empty();
            }
            Long originalPostId = resultSet.getObject("original_post_id", Long.class);
            return OptionalLong.of(originalPostId == null ? resultSet.getLong("id") : originalPostId.longValue());
        }, new Object[]{l});
    }

    public boolean exists(long l) {
        Integer n = (Integer)this.jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM forum_posts WHERE id = ? AND deleted = FALSE AND moderation_status = 'APPROVED'", Integer.class, new Object[]{l});
        return n != null && n > 0;
    }

    public long insertPost(String string, String string2, String string3, Long l, String string4, String string5, String string6, String string7) {
        GeneratedKeyHolder generatedKeyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource mapSqlParameterSource = new MapSqlParameterSource().addValue("studentHash", (Object)string).addValue("authorName", (Object)string2).addValue("content", (Object)string3).addValue("originalPostId", (Object)l, -5).addValue("imageFileName", (Object)string4).addValue("imageMime", (Object)string5).addValue("videoFileName", (Object)string6).addValue("videoMime", (Object)string7).addValue("createdAt", (Object)Timestamp.from(Instant.now()));
        this.jdbc.update("INSERT INTO forum_posts (student_hash, author_name, content, original_post_id, created_at,\n                         moderation_status, deleted, image_file_name, image_mime,\n                         video_file_name, video_mime)\nVALUES (:studentHash, :authorName, :content, :originalPostId, :createdAt,\n        'PENDING_REVIEW', FALSE, :imageFileName, :imageMime, :videoFileName, :videoMime)\n", (SqlParameterSource)mapSqlParameterSource, (KeyHolder)generatedKeyHolder, new String[]{"id"});
        return this.requiredKey((KeyHolder)generatedKeyHolder);
    }

    public boolean releasePostExists(String version) {
        Integer count = this.jdbc.getJdbcTemplate().queryForObject(
            "SELECT COUNT(*) FROM forum_posts WHERE student_hash = 'developer' AND moderation_reason = ?",
            Integer.class, "VERSION_UPDATE:" + version);
        // 即使帖子曾被删除也不重复补发，避免重启后反复打扰用户。
        return count != null && count > 0;
    }

    public long insertReleasePost(String version, String content) {
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource parameters = new MapSqlParameterSource()
            .addValue("content", content)
            .addValue("versionMarker", "VERSION_UPDATE:" + version)
            .addValue("createdAt", Timestamp.from(Instant.now()));
        // 开发者版本帖为系统直接批准的纯文本，不经过学生审核或 HTML 渲染。
        this.jdbc.update("INSERT INTO forum_posts (student_hash, author_name, content, original_post_id, created_at,\n"
            + "moderation_status, moderation_reason, moderation_model, moderated_at, moderated_by, deleted)\n"
            + "VALUES ('developer', '开发者', :content, NULL, :createdAt,\n"
            + "'APPROVED', :versionMarker, 'system', :createdAt, 'Developer', FALSE)", parameters, keyHolder, new String[]{"id"});
        return this.requiredKey(keyHolder);
    }

    public void updateModeration(long l, String string, String string2, Double d, String string3, String string4) {
        this.jdbc.getJdbcTemplate().update("UPDATE forum_posts SET moderation_status = ?, moderation_reason = ?,\n    moderation_confidence = ?, moderation_model = ?, moderated_at = ?, moderated_by = ?\nWHERE id = ? AND deleted = FALSE\n", new Object[]{string, string2, d, string3, Timestamp.from(Instant.now()), string4, l});
    }

    public boolean updatePinned(long id, boolean pinned, String operatorName) {
        // 只允许置顶公开且未删除的帖子，取消置顶时同步清除操作信息。
        return this.jdbc.getJdbcTemplate().update(
            "UPDATE forum_posts SET pinned = ?, pinned_at = ?, pinned_by = ? WHERE id = ? AND deleted = FALSE AND moderation_status = 'APPROVED'",
            pinned, pinned ? Timestamp.from(Instant.now()) : null, pinned ? operatorName : null, id) == 1;
    }

    public boolean softDelete(long l, String string) {
        return this.jdbc.getJdbcTemplate().update("UPDATE forum_posts SET deleted = TRUE, deleted_at = ?, deleted_by = ? WHERE id = ? AND deleted = FALSE", new Object[]{Timestamp.from(Instant.now()), string, l}) > 0;
    }

    public boolean likeExists(long l, String string) {
        Integer n = (Integer)this.jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM forum_post_likes WHERE post_id = ? AND student_hash = ?", Integer.class, new Object[]{l, string});
        return n != null && n > 0;
    }

    public void addLike(long l, String string) {
        this.jdbc.getJdbcTemplate().update("INSERT INTO forum_post_likes (post_id, student_hash, created_at) VALUES (?, ?, ?)", new Object[]{l, string, Timestamp.from(Instant.now())});
    }

    public void removeLike(long l, String string) {
        this.jdbc.getJdbcTemplate().update("DELETE FROM forum_post_likes WHERE post_id = ? AND student_hash = ?", new Object[]{l, string});
    }

    public long countLikes(long l) {
        Long l2 = (Long)this.jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM forum_post_likes WHERE post_id = ?", Long.class, new Object[]{l});
        return l2 == null ? 0L : l2;
    }

    public ForumComment insertComment(long l, String string, String string2, String string3) {
        Instant instant = Instant.now();
        GeneratedKeyHolder generatedKeyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource mapSqlParameterSource = new MapSqlParameterSource().addValue("postId", (Object)l).addValue("studentHash", (Object)string).addValue("authorName", (Object)string2).addValue("content", (Object)string3).addValue("createdAt", (Object)Timestamp.from(instant));
        this.jdbc.update("INSERT INTO forum_comments (post_id, student_hash, author_name, content, created_at) VALUES (:postId, :studentHash, :authorName, :content, :createdAt)", (SqlParameterSource)mapSqlParameterSource, (KeyHolder)generatedKeyHolder, new String[]{"id"});
        return new ForumComment(this.requiredKey((KeyHolder)generatedKeyHolder), l, string2, string3, instant, this.avatarUrl(string));
    }

    public List<ForumComment> findComments(long l) {
        return this.jdbc.getJdbcTemplate().query("SELECT c.id, c.post_id, c.author_name, c.content, c.created_at,\n       (SELECT a.file_name FROM user_avatars a WHERE a.student_hash = c.student_hash) AS author_avatar_file_name\nFROM forum_comments c WHERE c.post_id = ? ORDER BY c.created_at ASC, c.id ASC LIMIT 500\n", COMMENT_MAPPER, new Object[]{l});
    }

    private String avatarUrl(String string) {
        List list = this.jdbc.getJdbcTemplate().query("SELECT file_name FROM user_avatars WHERE student_hash = ?", (resultSet, n) -> resultSet.getString(1), new Object[]{string});
        return list.isEmpty() ? null : ForumRepository.mediaUrl("avatar", (String)list.get(0));
    }

    private long requiredKey(KeyHolder keyHolder) {
        Number number = keyHolder.getKey();
        if (number == null) {
            throw new IllegalStateException("The database did not return a forum post ID / \u6570\u636e\u5e93\u672a\u8fd4\u56de\u5e16\u5b50\u7f16\u53f7");
        }
        return number.longValue();
    }
}
