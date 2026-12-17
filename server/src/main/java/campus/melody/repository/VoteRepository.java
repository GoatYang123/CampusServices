package campus.melody.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class VoteRepository {
    private final JdbcTemplate jdbc;

    public VoteRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(long songId, String studentHash) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM song_votes WHERE song_id = ? AND student_hash = ?",
                Integer.class, songId, studentHash);
        return count != null && count > 0;
    }

    public void add(long songId, String studentHash, String requesterName) {
        jdbc.update("INSERT INTO song_votes (song_id, student_hash, requester_name, created_at) VALUES (?, ?, ?, ?)",
                songId, studentHash, requesterName, Timestamp.from(Instant.now()));
    }

    public void remove(long songId, String studentHash) {
        jdbc.update("DELETE FROM song_votes WHERE song_id = ? AND student_hash = ?", songId, studentHash);
    }

    public long count(long songId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM song_votes WHERE song_id = ?", Long.class, songId);
        return count == null ? 0 : count;
    }
}
