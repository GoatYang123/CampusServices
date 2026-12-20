/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Repository
 */
package campus.melody.repository;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VoteRepository {
    private final JdbcTemplate jdbc;

    public VoteRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(long songId, String studentHash) {
        Integer count = (Integer)this.jdbc.queryForObject("SELECT COUNT(*) FROM song_votes WHERE song_id = ? AND student_hash = ?", Integer.class, new Object[]{songId, studentHash});
        return count != null && count > 0;
    }

    public void add(long songId, String studentHash, String requesterName) {
        this.jdbc.update("INSERT INTO song_votes (song_id, student_hash, requester_name, created_at) VALUES (?, ?, ?, ?)", new Object[]{songId, studentHash, requesterName, Timestamp.from(Instant.now())});
    }

    public void remove(long songId, String studentHash) {
        this.jdbc.update("DELETE FROM song_votes WHERE song_id = ? AND student_hash = ?", new Object[]{songId, studentHash});
    }

    public long count(long songId) {
        Long count = (Long)this.jdbc.queryForObject("SELECT COUNT(*) FROM song_votes WHERE song_id = ?", Long.class, new Object[]{songId});
        return count == null ? 0L : count;
    }
}
