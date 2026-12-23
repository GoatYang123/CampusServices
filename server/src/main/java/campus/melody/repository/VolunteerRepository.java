package campus.melody.repository;

import campus.melody.model.VolunteerParticipation;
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
        return jdbc.query("SELECT t.id, t.title, t.description, t.service_date, t.duration_hours, t.reward, t.author_name, t.author_hash, t.capacity, t.created_at,\n"
            + "(SELECT COUNT(*) FROM volunteer_participations p WHERE p.task_id = t.id AND p.status = 'CONFIRMED') AS confirmed_count\n"
            + "FROM volunteer_tasks t ORDER BY CASE WHEN t.service_date >= CURRENT_DATE THEN 0 ELSE 1 END, t.service_date ASC, t.id DESC LIMIT 500", (rs, rowNum) -> new VolunteerTask(
            rs.getLong("id"), rs.getString("title"), rs.getString("description"),
            rs.getObject("service_date", LocalDate.class), rs.getBigDecimal("duration_hours"),
            rs.getString("reward"), rs.getString("author_name"), rs.getString("author_hash"), rs.getInt("capacity"), rs.getInt("confirmed_count"), null, rs.getTimestamp("created_at").toInstant()));
    }

    public long insert(String title, String description, LocalDate serviceDate, BigDecimal durationHours,
        String reward, String authorName, String authorHash, int capacity) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource parameters = new MapSqlParameterSource()
            .addValue("title", title).addValue("description", description)
            .addValue("serviceDate", serviceDate).addValue("durationHours", durationHours)
            .addValue("reward", reward).addValue("authorName", authorName).addValue("authorHash", authorHash)
            .addValue("capacity", capacity).addValue("createdAt", Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO volunteer_tasks (title, description, service_date, duration_hours, reward, author_name, author_hash, capacity, created_at)\n"
            + "VALUES (:title, :description, :serviceDate, :durationHours, :reward, :authorName, :authorHash, :capacity, :createdAt)",
            parameters, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) throw new IllegalStateException("Could not create volunteer task / 无法创建志愿任务");
        return key.longValue();
    }

    public VolunteerTask findById(long id) {
        return jdbc.query("SELECT t.id, t.title, t.description, t.service_date, t.duration_hours, t.reward, t.author_name, t.author_hash, t.capacity, t.created_at,\n"
            + "(SELECT COUNT(*) FROM volunteer_participations p WHERE p.task_id = t.id AND p.status = 'CONFIRMED') AS confirmed_count\n"
            + "FROM volunteer_tasks t WHERE t.id = :id", new MapSqlParameterSource("id", id), (rs, rowNum) -> new VolunteerTask(
            rs.getLong("id"), rs.getString("title"), rs.getString("description"),
            rs.getObject("service_date", LocalDate.class), rs.getBigDecimal("duration_hours"),
            rs.getString("reward"), rs.getString("author_name"), rs.getString("author_hash"), rs.getInt("capacity"), rs.getInt("confirmed_count"), null, rs.getTimestamp("created_at").toInstant()))
            .stream().findFirst().orElse(null);
    }

    public boolean delete(long id) {
        return jdbc.getJdbcTemplate().update("DELETE FROM volunteer_tasks WHERE id = ?", id) == 1;
    }

    public String findMyStatus(long taskId, String studentHash) {
        List<String> statuses = jdbc.getJdbcTemplate().queryForList(
            "SELECT status FROM volunteer_participations WHERE task_id = ? AND student_hash = ?",
            String.class, taskId, studentHash);
        return statuses.stream().findFirst().orElse(null);
    }

    public VolunteerParticipation insertParticipation(long taskId, String studentHash, String studentName,
        String status, int position) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource parameters = new MapSqlParameterSource()
            .addValue("taskId", taskId).addValue("studentHash", studentHash).addValue("studentName", studentName)
            .addValue("status", status).addValue("position", position).addValue("createdAt", Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO volunteer_participations (task_id, student_hash, student_name, status, position, created_at)\n"
            + "VALUES (:taskId, :studentHash, :studentName, :status, :position, :createdAt)", parameters, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) throw new IllegalStateException("Could not create participation / 无法创建报名记录");
        return new VolunteerParticipation(key.longValue(), taskId, studentHash, studentName, status, position, Instant.now());
    }

    public int nextWaitlistPosition(long taskId) {
        Integer next = jdbc.getJdbcTemplate().queryForObject(
            "SELECT COALESCE(MAX(position), 0) + 1 FROM volunteer_participations WHERE task_id = ? AND status = 'WAITLIST'",
            Integer.class, taskId);
        return next == null ? 1 : next;
    }

    public List<VolunteerParticipation> findParticipants(long taskId) {
        return jdbc.query("SELECT id, task_id, student_hash, student_name, status, position, created_at\n"
            + "FROM volunteer_participations WHERE task_id = :taskId AND status IN ('CONFIRMED', 'WAITLIST')\n"
            + "ORDER BY CASE WHEN status = 'CONFIRMED' THEN 0 ELSE 1 END, created_at ASC, id ASC",
            new MapSqlParameterSource("taskId", taskId), (rs, rowNum) -> new VolunteerParticipation(
                rs.getLong("id"), rs.getLong("task_id"), rs.getString("student_hash"), rs.getString("student_name"),
                rs.getString("status"), rs.getInt("position"), rs.getTimestamp("created_at").toInstant()));
    }

    public VolunteerParticipation findParticipantById(long id) {
        return jdbc.query("SELECT id, task_id, student_hash, student_name, status, position, created_at\n"
            + "FROM volunteer_participations WHERE id = :id", new MapSqlParameterSource("id", id),
            (rs, rowNum) -> new VolunteerParticipation(rs.getLong("id"), rs.getLong("task_id"),
                rs.getString("student_hash"), rs.getString("student_name"), rs.getString("status"),
                rs.getInt("position"), rs.getTimestamp("created_at").toInstant()))
            .stream().findFirst().orElse(null);
    }

    public boolean promoteNextWaitlist(long taskId) {
        List<Long> candidates = jdbc.getJdbcTemplate().queryForList(
            "SELECT id FROM volunteer_participations WHERE task_id = ? AND status = 'WAITLIST' ORDER BY position ASC, created_at ASC, id ASC LIMIT 1",
            Long.class, taskId);
        if (candidates.isEmpty()) return false;
        return jdbc.getJdbcTemplate().update(
            "UPDATE volunteer_participations SET status = 'CONFIRMED' WHERE id = ? AND status = 'WAITLIST'", candidates.get(0)) == 1;
    }

    public boolean cancelParticipation(long id, String studentHash) {
        return jdbc.getJdbcTemplate().update(
            "UPDATE volunteer_participations SET status = 'CANCELLED', cancelled_at = ? WHERE id = ? AND student_hash = ? AND status IN ('CONFIRMED', 'WAITLIST')",
            Timestamp.from(Instant.now()), id, studentHash) == 1;
    }

    public Instant lastCancellation(String studentHash) {
        return jdbc.getJdbcTemplate().query("SELECT last_cancelled_at FROM volunteer_cancellations WHERE student_hash = ?",
            rs -> rs.next() ? rs.getTimestamp(1).toInstant() : null, studentHash);
    }

    public void recordCancellation(String studentHash) {
        jdbc.getJdbcTemplate().update("MERGE INTO volunteer_cancellations (student_hash, last_cancelled_at) KEY(student_hash) VALUES (?, ?)",
            studentHash, Timestamp.from(Instant.now()));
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
