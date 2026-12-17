package campus.melody.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Repository
public class ForumModeratorRepository {
    private final JdbcTemplate jdbc;

    public ForumModeratorRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isModerator(String studentHash) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM forum_moderators WHERE student_hash = ?", Integer.class, studentHash);
        return count != null && count > 0;
    }

    public Set<String> findAllHashes() {
        return new HashSet<>(jdbc.queryForList("SELECT student_hash FROM forum_moderators", String.class));
    }

    public void grant(String studentHash, String studentName, String grantedBy) {
        jdbc.update("""
                MERGE INTO forum_moderators (student_hash, student_name, granted_by, created_at)
                KEY(student_hash) VALUES (?, ?, ?, ?)
                """, studentHash, studentName, grantedBy, Timestamp.from(Instant.now()));
    }

    public void revoke(String studentHash) {
        jdbc.update("DELETE FROM forum_moderators WHERE student_hash = ?", studentHash);
    }
}
