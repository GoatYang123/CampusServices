package campus.melody.repository;

import campus.melody.model.SongWithVotes;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class SongRepository {
    public static final String AUTO_REVIEWER = "免审核自动通过";
    private static final RowMapper<SongWithVotes> ROW_MAPPER = (rs, n) -> new SongWithVotes(
            rs.getLong("id"), rs.getString("student_hash"), rs.getString("requester_name"),
            rs.getString("song_name"), rs.getString("artist"), rs.getString("message"),
            rs.getLong("vote_count"), rs.getBoolean("voted_by_me"), rs.getBoolean("played"),
            rs.getString("review_status"), rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("played_at") == null ? null : rs.getTimestamp("played_at").toInstant(),
            rs.getTimestamp("reviewed_at") == null ? null : rs.getTimestamp("reviewed_at").toInstant(),
            rs.getString("reviewed_by"), rs.getObject("netease_song_id", Long.class),
            rs.getString("cover_url"), rs.getObject("duration_ms", Long.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SongRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<SongWithVotes> findPublic(String filter, String query, String currentHash) {
        return find(filter, query, currentHash, true);
    }

    public List<SongWithVotes> findAdmin(String filter, String query) {
        return find(filter, query, null, false);
    }

    private List<SongWithVotes> find(String filter, String query, String currentHash, boolean publicOnly) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.*, COUNT(v.student_hash) AS vote_count,
                       COALESCE(MAX(CASE WHEN v.student_hash = :currentHash THEN 1 ELSE 0 END), 0) = 1 AS voted_by_me
                FROM song_requests s
                LEFT JOIN song_votes v ON v.song_id = s.id
                WHERE 1 = 1
                """);
        Map<String, Object> params = new HashMap<>();
        params.put("currentHash", currentHash == null ? "" : currentHash);
        if (publicOnly) sql.append(" AND s.review_status = 'APPROVED'");
        if ("pending".equals(filter)) {
            sql.append(" AND s.played = FALSE AND s.review_status = 'APPROVED'");
        } else if ("played".equals(filter)) {
            sql.append(" AND s.played = TRUE AND s.review_status = 'APPROVED'");
        } else if (!publicOnly && "review".equals(filter)) {
            sql.append(" AND s.review_status = 'PENDING'");
        } else if (!publicOnly && "rejected".equals(filter)) {
            sql.append(" AND s.review_status = 'REJECTED'");
        }
        if (query != null && !query.isBlank()) {
            sql.append(" AND (LOWER(s.song_name) LIKE :query OR LOWER(s.artist) LIKE :query")
                    .append(" OR LOWER(s.requester_name) LIKE :query)");
            params.put("query", "%" + query.strip().toLowerCase() + "%");
        }
        sql.append("""
                GROUP BY s.id, s.student_hash, s.requester_name, s.song_name, s.artist,
                         s.message, s.played, s.review_status, s.created_at, s.played_at,
                         s.reviewed_at, s.reviewed_by, s.netease_song_id, s.cover_url, s.duration_ms
                ORDER BY s.played ASC, vote_count DESC, s.created_at ASC
                LIMIT 1000
                """);
        return jdbc.query(sql.toString(), params, ROW_MAPPER);
    }

    public Optional<SongWithVotes> findById(long id, String currentHash) {
        Map<String, Object> params = Map.of("id", id, "currentHash", currentHash == null ? "" : currentHash);
        List<SongWithVotes> result = jdbc.query("""
                SELECT s.*, COUNT(v.student_hash) AS vote_count,
                       COALESCE(MAX(CASE WHEN v.student_hash = :currentHash THEN 1 ELSE 0 END), 0) = 1 AS voted_by_me
                FROM song_requests s
                LEFT JOIN song_votes v ON v.song_id = s.id
                WHERE s.id = :id
                GROUP BY s.id, s.student_hash, s.requester_name, s.song_name, s.artist,
                         s.message, s.played, s.review_status, s.created_at, s.played_at,
                         s.reviewed_at, s.reviewed_by, s.netease_song_id, s.cover_url, s.duration_ms
                """, params, ROW_MAPPER);
        return result.stream().findFirst();
    }

    public boolean existsByStudentHash(String studentHash) {
        Integer count = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM song_requests WHERE student_hash = ?", Integer.class, studentHash);
        return count != null && count > 0;
    }

    public boolean existsByStudentHashAndPeriod(String studentHash, Instant start, Instant end) {
        return countByStudentHashAndPeriod(studentHash, start, end) > 0;
    }

    public int countByStudentHashAndPeriod(String studentHash, Instant start, Instant end) {
        Integer count = jdbc.getJdbcTemplate().queryForObject("""
                SELECT COUNT(*) FROM song_requests
                WHERE student_hash = ? AND created_at >= ? AND created_at < ?
                """, Integer.class, studentHash, Timestamp.from(start), Timestamp.from(end));
        return count == null ? 0 : count;
    }

    public Optional<String> findReviewStatusByStudentHash(String studentHash) {
        List<String> statuses = jdbc.getJdbcTemplate().queryForList(
                "SELECT review_status FROM song_requests WHERE student_hash = ? ORDER BY id DESC LIMIT 1",
                String.class, studentHash);
        return statuses.stream().findFirst();
    }

    public Optional<String> findReviewStatusByStudentHashAndPeriod(String studentHash, Instant start, Instant end) {
        List<String> statuses = jdbc.getJdbcTemplate().queryForList("""
                SELECT review_status FROM song_requests
                WHERE student_hash = ? AND created_at >= ? AND created_at < ?
                ORDER BY id DESC LIMIT 1
                """, String.class, studentHash, Timestamp.from(start), Timestamp.from(end));
        return statuses.stream().findFirst();
    }

    public void lockSubmissionSettings() {
        // H2 的 MVCC 下，仅 SELECT FOR UPDATE 仍可能让并发事务同时读到旧值。
        // 通过同值更新先取得真实行写锁，再执行额度读取与投稿写入。
        jdbc.getJdbcTemplate().update("UPDATE app_settings SET updated_at = updated_at WHERE id = 1");
    }

    public boolean isApprovedAndPending(long id) {
        List<Boolean> result = jdbc.getJdbcTemplate().query(
                "SELECT played FROM song_requests WHERE id = ? AND review_status = 'APPROVED'",
                (rs, n) -> !rs.getBoolean("played"), id);
        return result.stream().findFirst().orElse(false);
    }

    public long insert(String studentHash, String requesterName, String songName, String artist,
            String message, Long neteaseSongId, String coverUrl, Long durationMs) {
        return insert(studentHash, requesterName, songName, artist, message,
                neteaseSongId, coverUrl, durationMs, true);
    }

    public long insert(String studentHash, String requesterName, String songName, String artist,
            String message, Long neteaseSongId, String coverUrl, Long durationMs, boolean reviewRequired) {
        Instant now = Instant.now();
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("studentHash", studentHash).addValue("requesterName", requesterName)
                .addValue("songName", songName).addValue("artist", artist).addValue("message", message)
                .addValue("neteaseSongId", neteaseSongId).addValue("coverUrl", coverUrl)
                .addValue("durationMs", durationMs).addValue("createdAt", Timestamp.from(now))
                .addValue("reviewStatus", reviewRequired ? "PENDING" : "APPROVED")
                .addValue("reviewedAt", reviewRequired ? null : Timestamp.from(now))
                .addValue("reviewedBy", reviewRequired ? null : AUTO_REVIEWER);
        jdbc.update("""
                INSERT INTO song_requests
                    (student_hash, requester_name, song_name, artist, message, netease_song_id,
                     cover_url, duration_ms, played, review_status, created_at, reviewed_at, reviewed_by)
                VALUES
                    (:studentHash, :requesterName, :songName, :artist, :message, :neteaseSongId,
                     :coverUrl, :durationMs, FALSE, :reviewStatus, :createdAt, :reviewedAt, :reviewedBy)
                """, params, keys, new String[]{"id"});
        Number id = keys.getKey();
        if (id == null) throw new IllegalStateException("The database did not return a request ID / 数据库未返回点歌记录编号");
        return id.longValue();
    }

    public int approveAllPending() {
        return jdbc.getJdbcTemplate().update("""
                UPDATE song_requests
                SET review_status = 'APPROVED', reviewed_at = ?, reviewed_by = ?
                WHERE review_status = 'PENDING' AND played = FALSE
                """, Timestamp.from(Instant.now()), AUTO_REVIEWER);
    }

    public boolean setReviewStatus(long id, String status, String moderator) {
        return jdbc.getJdbcTemplate().update("""
                UPDATE song_requests SET review_status = ?, reviewed_at = ?, reviewed_by = ?
                WHERE id = ? AND played = FALSE
                """, status, Timestamp.from(Instant.now()), moderator, id) == 1;
    }

    public boolean setPlayed(long id, boolean played) {
        return jdbc.getJdbcTemplate().update("""
                UPDATE song_requests SET played = ?, played_at = ?
                WHERE id = ? AND review_status = 'APPROVED'
                """, played, played ? Timestamp.from(Instant.now()) : null, id) == 1;
    }

    public boolean delete(long id) {
        return jdbc.getJdbcTemplate().update("DELETE FROM song_requests WHERE id = ?", id) == 1;
    }

    public long countApproved(boolean played) {
        Long count = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM song_requests WHERE played = ? AND review_status = 'APPROVED'",
                Long.class, played);
        return count == null ? 0 : count;
    }

    public long countByReviewStatus(String status) {
        Long count = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM song_requests WHERE review_status = ?", Long.class, status);
        return count == null ? 0 : count;
    }
}
