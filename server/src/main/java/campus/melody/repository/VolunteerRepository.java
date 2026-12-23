package campus.melody.repository;

import campus.melody.model.VolunteerTask;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class VolunteerRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public VolunteerRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<VolunteerTask> findAll() {
        return jdbc.query("SELECT id, title, description, service_date, duration_hours, reward, author_name, created_at\n"
            + "FROM volunteer_tasks ORDER BY service_date ASC, id DESC LIMIT 500", (rs, rowNum) -> new VolunteerTask(
            rs.getLong("id"), rs.getString("title"), rs.getString("description"),
            rs.getObject("service_date", LocalDate.class), rs.getBigDecimal("duration_hours"),
            rs.getString("reward"), rs.getString("author_name"), rs.getTimestamp("created_at").toInstant()));
    }

    public long insert(String title, String description, LocalDate serviceDate, BigDecimal durationHours,
        String reward, String authorName) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource parameters = new MapSqlParameterSource()
            .addValue("title", title).addValue("description", description)
            .addValue("serviceDate", serviceDate).addValue("durationHours", durationHours)
            .addValue("reward", reward).addValue("authorName", authorName)
            .addValue("createdAt", Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO volunteer_tasks (title, description, service_date, duration_hours, reward, author_name, created_at)\n"
            + "VALUES (:title, :description, :serviceDate, :durationHours, :reward, :authorName, :createdAt)",
            parameters, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) throw new IllegalStateException("Could not create volunteer task / 无法创建志愿任务");
        return key.longValue();
    }

    public boolean delete(long id) {
        return jdbc.getJdbcTemplate().update("DELETE FROM volunteer_tasks WHERE id = ?", id) == 1;
    }

    public boolean hasStudentAccess(String studentHash) {
        Integer count = jdbc.getJdbcTemplate().queryForObject(
            "SELECT COUNT(*) FROM volunteer_student_access WHERE student_hash = ?", Integer.class, studentHash);
        return count != null && count > 0;
    }

    public void setStudentAccess(String studentHash, String studentName, boolean enabled, String admin) {
        if (enabled) {
            jdbc.update("MERGE INTO volunteer_student_access (student_hash, student_name, granted_by, created_at)\n"
                + "KEY(student_hash) VALUES (:studentHash, :studentName, :admin, :createdAt)",
                new MapSqlParameterSource().addValue("studentHash", studentHash).addValue("studentName", studentName)
                    .addValue("admin", admin).addValue("createdAt", Timestamp.from(Instant.now())));
        } else {
            jdbc.getJdbcTemplate().update("DELETE FROM volunteer_student_access WHERE student_hash = ?", studentHash);
        }
    }

    public Set<String> findStudentAccessHashes() {
        return Set.copyOf(jdbc.getJdbcTemplate().queryForList(
            "SELECT student_hash FROM volunteer_student_access", String.class));
    }

    public void revokeStudentAccess(String studentHash) {
        jdbc.getJdbcTemplate().update("DELETE FROM volunteer_student_access WHERE student_hash = ?", studentHash);
    }
}
