package campus.melody.repository;

import campus.melody.service.GpaCalculatorService.Assessment;
import campus.melody.service.GpaCalculatorService.Category;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class GpaGradeRepository {
    private final JdbcTemplate jdbc;

    public GpaGradeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CourseSummary> listCourses(String studentHash) {
        return jdbc.query("""
                SELECT subject_name, updated_at FROM gpa_courses
                WHERE student_hash = ?
                ORDER BY updated_at DESC, subject_name ASC
                """, (rs, rowNum) -> new CourseSummary(
                rs.getString("subject_name"), rs.getTimestamp("updated_at").toInstant()), studentHash);
    }

    public Optional<StoredCourse> findCourse(String studentHash, String subjectKey) {
        List<CourseRow> rows = jdbc.query("""
                SELECT subject_name, target, updated_at FROM gpa_courses
                WHERE student_hash = ? AND subject_key = ?
                """, (rs, rowNum) -> new CourseRow(rs.getString("subject_name"),
                rs.getBigDecimal("target"), rs.getTimestamp("updated_at").toInstant()), studentHash, subjectKey);
        if (rows.isEmpty()) return Optional.empty();

        CourseRow course = rows.get(0);
        List<Assessment> assessments = jdbc.query("""
                SELECT assessment_name, category, weight_percent, score_percent
                FROM gpa_assessments
                WHERE student_hash = ? AND subject_key = ?
                ORDER BY item_order
                """, (rs, rowNum) -> new Assessment(rs.getString("assessment_name"),
                Category.valueOf(rs.getString("category")), rs.getBigDecimal("weight_percent"),
                rs.getBigDecimal("score_percent")), studentHash, subjectKey);
        return Optional.of(new StoredCourse(course.subject(), course.target(), assessments, course.updatedAt()));
    }

    @Transactional
    public void replaceCourse(String studentHash, String subjectKey, String subject, BigDecimal target,
                              List<Assessment> assessments, Instant updatedAt) {
        jdbc.update("""
                MERGE INTO gpa_courses (student_hash, subject_key, subject_name, target, updated_at)
                KEY(student_hash, subject_key) VALUES (?, ?, ?, ?, ?)
                """, studentHash, subjectKey, subject, target, Timestamp.from(updatedAt));
        jdbc.update("DELETE FROM gpa_assessments WHERE student_hash = ? AND subject_key = ?", studentHash, subjectKey);
        jdbc.batchUpdate("""
                INSERT INTO gpa_assessments
                    (student_hash, subject_key, item_order, assessment_name, category, weight_percent, score_percent)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, assessments, assessments.size(), (statement, item) -> {
            statement.setString(1, studentHash);
            statement.setString(2, subjectKey);
            statement.setInt(3, assessments.indexOf(item));
            statement.setString(4, item.name());
            statement.setString(5, item.category().name());
            statement.setBigDecimal(6, item.weight());
            statement.setBigDecimal(7, item.score());
        });
    }

    public int deleteCourse(String studentHash, String subjectKey) {
        return jdbc.update("DELETE FROM gpa_courses WHERE student_hash = ? AND subject_key = ?",
                studentHash, subjectKey);
    }

    private record CourseRow(String subject, BigDecimal target, Instant updatedAt) {
    }

    public record CourseSummary(String subject, Instant updatedAt) {
    }

    public record StoredCourse(String subject, BigDecimal target, List<Assessment> assessments, Instant updatedAt) {
        public StoredCourse {
            assessments = List.copyOf(assessments);
        }
    }
}
