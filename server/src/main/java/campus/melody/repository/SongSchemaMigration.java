package campus.melody.repository;

import java.util.List;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 将旧版“每名学生永久一首”的唯一约束平滑升级为学期额度。 */
@Component
public class SongSchemaMigration implements InitializingBean {
    private final JdbcTemplate jdbc;

    public SongSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> constraints = jdbc.queryForList("""
                SELECT constraint_name FROM information_schema.table_constraints
                WHERE LOWER(constraint_schema) = 'public' AND LOWER(table_name) = 'song_requests'
                  AND constraint_type = 'UNIQUE'
                """, String.class);
        for (String constraint : constraints) {
            List<String> columns = jdbc.queryForList("""
                    SELECT column_name FROM information_schema.key_column_usage
                    WHERE LOWER(constraint_schema) = 'public' AND LOWER(table_name) = 'song_requests'
                      AND constraint_name = ?
                    """, String.class, constraint);
            if (columns.size() == 1 && "STUDENT_HASH".equalsIgnoreCase(columns.get(0))) {
                if (!constraint.matches("[A-Za-z0-9_]+")) {
                    throw new IllegalStateException("Unexpected song constraint identifier");
                }
                jdbc.execute("ALTER TABLE song_requests DROP CONSTRAINT \"" + constraint + "\"");
            }
        }
    }
}
