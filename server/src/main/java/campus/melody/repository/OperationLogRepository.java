package campus.melody.repository;

import campus.melody.model.OperationLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class OperationLogRepository {
    private final JdbcTemplate jdbc;

    public OperationLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(String actor, String action, String target) {
        jdbc.update("INSERT INTO operation_logs (actor, action, target, created_at) VALUES (?, ?, ?, ?)",
                actor, action, target, Timestamp.from(Instant.now()));
    }

    public List<OperationLog> latest() {
        return jdbc.query("""
                SELECT id, actor, action, target, created_at
                FROM operation_logs ORDER BY id DESC LIMIT 100
                """, (rs, rowNum) -> new OperationLog(
                rs.getLong("id"), rs.getString("actor"), rs.getString("action"),
                rs.getString("target"), rs.getTimestamp("created_at").toInstant()));
    }
}
