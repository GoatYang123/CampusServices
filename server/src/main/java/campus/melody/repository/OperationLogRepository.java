/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Repository
 */
package campus.melody.repository;

import campus.melody.model.OperationLog;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OperationLogRepository {
    private final JdbcTemplate jdbc;

    public OperationLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(String actor, String action, String target) {
        this.jdbc.update("INSERT INTO operation_logs (actor, action, target, created_at) VALUES (?, ?, ?, ?)", new Object[]{actor, action, target, Timestamp.from(Instant.now())});
    }

    public List<OperationLog> latest() {
        return this.jdbc.query("SELECT id, actor, action, target, created_at\nFROM operation_logs ORDER BY id DESC LIMIT 100\n", (rs, rowNum) -> new OperationLog(rs.getLong("id"), rs.getString("actor"), rs.getString("action"), rs.getString("target"), rs.getTimestamp("created_at").toInstant()));
    }
}
