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
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class SongRepository {
    private static final RowMapper<SongWithVotes> ROW_MAPPER = (resultSet, n) -> new SongWithVotes(resultSet.getLong("id"), resultSet.getString("student_hash"), resultSet.getString("requester_name"), resultSet.getString("song_name"), resultSet.getString("artist"), resultSet.getString("message"), resultSet.getLong("vote_count"), resultSet.getBoolean("voted_by_me"), resultSet.getBoolean("played"), resultSet.getString("review_status"), resultSet.getTimestamp("created_at").toInstant(), resultSet.getTimestamp("played_at") == null ? null : resultSet.getTimestamp("played_at").toInstant(), resultSet.getTimestamp("reviewed_at") == null ? null : resultSet.getTimestamp("reviewed_at").toInstant(), resultSet.getString("reviewed_by"), resultSet.getObject("netease_song_id", Long.class), resultSet.getString("cover_url"), resultSet.getObject("duration_ms", Long.class));
    private final NamedParameterJdbcTemplate jdbc;

    public SongRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.jdbc = namedParameterJdbcTemplate;
    }

    public List<SongWithVotes> findPublic(String string, String string2, String string3) {
        return this.find(string, string2, string3, true);
    }

    public List<SongWithVotes> findAdmin(String string, String string2) {
        return this.find(string, string2, null, false);
    }

    private List<SongWithVotes> find(String string, String string2, String string3, boolean bl) {
        StringBuilder stringBuilder = new StringBuilder("SELECT s.*, COUNT(v.student_hash) AS vote_count,\n       COALESCE(MAX(CASE WHEN v.student_hash = :currentHash THEN 1 ELSE 0 END), 0) = 1 AS voted_by_me\nFROM song_requests s\nLEFT JOIN song_votes v ON v.song_id = s.id\nWHERE 1 = 1\n");
        HashMap<String, Object> hashMap = new HashMap<String, Object>();
        hashMap.put("currentHash", string3 == null ? "" : string3);
        if (bl) {
            stringBuilder.append(" AND s.review_status = 'APPROVED'");
        }
        if ("pending".equals(string)) {
            stringBuilder.append(" AND s.played = FALSE AND s.review_status = 'APPROVED'");
        } else if ("played".equals(string)) {
            stringBuilder.append(" AND s.played = TRUE AND s.review_status = 'APPROVED'");
        } else if (!bl && "review".equals(string)) {
            stringBuilder.append(" AND s.review_status = 'PENDING'");
        } else if (!bl && "rejected".equals(string)) {
            stringBuilder.append(" AND s.review_status = 'REJECTED'");
        }
        if (string2 != null && !string2.isBlank()) {
            stringBuilder.append(" AND (LOWER(s.song_name) LIKE :query OR LOWER(s.artist) LIKE :query").append(" OR LOWER(s.requester_name) LIKE :query)");
            hashMap.put("query", "%" + string2.strip().toLowerCase() + "%");
        }
        stringBuilder.append(" ");
        stringBuilder.append("GROUP BY s.id, s.student_hash, s.requester_name, s.song_name, s.artist,\n         s.message, s.played, s.review_status, s.created_at, s.played_at,\n         s.reviewed_at, s.reviewed_by, s.netease_song_id, s.cover_url, s.duration_ms\nORDER BY s.played ASC, vote_count DESC, s.created_at ASC\nLIMIT 1000\n");
        return this.jdbc.query(stringBuilder.toString(), hashMap, ROW_MAPPER);
    }

    public Optional<SongWithVotes> findById(long l, String string) {
        Map<String, Object> map = Map.of("id", l, "currentHash", string == null ? "" : string);
        List<SongWithVotes> list = this.jdbc.query("SELECT s.*, COUNT(v.student_hash) AS vote_count,\n       COALESCE(MAX(CASE WHEN v.student_hash = :currentHash THEN 1 ELSE 0 END), 0) = 1 AS voted_by_me\nFROM song_requests s\nLEFT JOIN song_votes v ON v.song_id = s.id\nWHERE s.id = :id\nGROUP BY s.id, s.student_hash, s.requester_name, s.song_name, s.artist,\n         s.message, s.played, s.review_status, s.created_at, s.played_at,\n         s.reviewed_at, s.reviewed_by, s.netease_song_id, s.cover_url, s.duration_ms\n", map, ROW_MAPPER);
        return list.stream().findFirst();
    }

    public boolean existsByStudentHash(String string) {
        Integer n = (Integer)this.jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM song_requests WHERE student_hash = ?", Integer.class, new Object[]{string});
        return n != null && n > 0;
    }

    public Optional<String> findReviewStatusByStudentHash(String string) {
        // 每名学生最多一条有效投稿，按 ID 取最新记录以兼容历史数据。
        List<String> statuses = this.jdbc.getJdbcTemplate().queryForList(
            "SELECT review_status FROM song_requests WHERE student_hash = ? ORDER BY id DESC LIMIT 1",
            String.class, string);
        return statuses.stream().findFirst();
    }

    public boolean isApprovedAndPending(long l) {
        List<Boolean> list = this.jdbc.getJdbcTemplate().query("SELECT played FROM song_requests WHERE id = ? AND review_status = 'APPROVED'", (resultSet, n) -> !resultSet.getBoolean("played"), new Object[]{l});
        return list.stream().findFirst().orElse(false);
    }

    public long insert(String string, String string2, String string3, String string4, String string5, Long l, String string6, Long l2) {
        GeneratedKeyHolder generatedKeyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource mapSqlParameterSource = new MapSqlParameterSource().addValue("studentHash", (Object)string).addValue("requesterName", (Object)string2).addValue("songName", (Object)string3).addValue("artist", (Object)string4).addValue("message", (Object)string5).addValue("neteaseSongId", (Object)l).addValue("coverUrl", (Object)string6).addValue("durationMs", (Object)l2).addValue("createdAt", (Object)Timestamp.from(Instant.now()));
        this.jdbc.update("INSERT INTO song_requests\n    (student_hash, requester_name, song_name, artist, message, netease_song_id, cover_url, duration_ms, played, review_status, created_at)\nVALUES\n    (:studentHash, :requesterName, :songName, :artist, :message, :neteaseSongId, :coverUrl, :durationMs, FALSE, 'PENDING', :createdAt)\n", (SqlParameterSource)mapSqlParameterSource, (KeyHolder)generatedKeyHolder, new String[]{"id"});
        Number number = generatedKeyHolder.getKey();
        if (number == null) {
            throw new IllegalStateException("The database did not return a request ID / \u6570\u636e\u5e93\u672a\u8fd4\u56de\u70b9\u6b4c\u8bb0\u5f55\u7f16\u53f7");
        }
        return number.longValue();
    }

    public boolean setReviewStatus(long l, String string, String string2) {
        return this.jdbc.getJdbcTemplate().update("UPDATE song_requests\nSET review_status = ?, reviewed_at = ?, reviewed_by = ?\nWHERE id = ? AND played = FALSE\n", new Object[]{string, Timestamp.from(Instant.now()), string2, l}) == 1;
    }

    public boolean setPlayed(long l, boolean bl) {
        return this.jdbc.getJdbcTemplate().update("UPDATE song_requests\nSET played = ?, played_at = ?\nWHERE id = ? AND review_status = 'APPROVED'\n", new Object[]{bl, bl ? Timestamp.from(Instant.now()) : null, l}) == 1;
    }

    public boolean delete(long l) {
        return this.jdbc.getJdbcTemplate().update("DELETE FROM song_requests WHERE id = ?", new Object[]{l}) == 1;
    }

    public long countApproved(boolean bl) {
        Long l = (Long)this.jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM song_requests WHERE played = ? AND review_status = 'APPROVED'", Long.class, new Object[]{bl});
        return l == null ? 0L : l;
    }

    public long countByReviewStatus(String string) {
        Long l = (Long)this.jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM song_requests WHERE review_status = ?", Long.class, new Object[]{string});
        return l == null ? 0L : l;
    }
}
