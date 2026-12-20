/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Repository
 *  org.springframework.transaction.annotation.Transactional
 */
package campus.melody.repository;

import campus.melody.service.GpaCalculatorService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class GpaGradeRepository {
    private final JdbcTemplate jdbc;

    public GpaGradeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CourseSummary> listCourses(String studentHash) {
        return this.jdbc.query("SELECT subject_name, updated_at FROM gpa_courses\nWHERE student_hash = ?\nORDER BY updated_at DESC, subject_name ASC\n", (rs, rowNum) -> new CourseSummary(rs.getString("subject_name"), rs.getTimestamp("updated_at").toInstant()), new Object[]{studentHash});
    }

    public Optional<StoredCourse> findCourse(String studentHash, String subjectKey) {
        List rows = this.jdbc.query("SELECT subject_name, target, updated_at FROM gpa_courses\nWHERE student_hash = ? AND subject_key = ?\n", (rs, rowNum) -> new CourseRow(rs.getString("subject_name"), rs.getBigDecimal("target"), rs.getTimestamp("updated_at").toInstant()), new Object[]{studentHash, subjectKey});
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        CourseRow course = (CourseRow)rows.get(0);
        List assessments = this.jdbc.query("SELECT assessment_name, category, weight_percent, score_percent\nFROM gpa_assessments\nWHERE student_hash = ? AND subject_key = ?\nORDER BY item_order\n", (rs, rowNum) -> new GpaCalculatorService.Assessment(rs.getString("assessment_name"), GpaCalculatorService.Category.valueOf(rs.getString("category")), rs.getBigDecimal("weight_percent"), rs.getBigDecimal("score_percent")), new Object[]{studentHash, subjectKey});
        return Optional.of(new StoredCourse(course.subject(), course.target(), assessments, course.updatedAt()));
    }

    @Transactional
    public void replaceCourse(String studentHash, String subjectKey, String subject, BigDecimal target, List<GpaCalculatorService.Assessment> assessments, Instant updatedAt) {
        this.jdbc.update("MERGE INTO gpa_courses (student_hash, subject_key, subject_name, target, updated_at)\nKEY(student_hash, subject_key) VALUES (?, ?, ?, ?, ?)\n", new Object[]{studentHash, subjectKey, subject, target, Timestamp.from(updatedAt)});
        this.jdbc.update("DELETE FROM gpa_assessments WHERE student_hash = ? AND subject_key = ?", new Object[]{studentHash, subjectKey});
        this.jdbc.batchUpdate("INSERT INTO gpa_assessments\n    (student_hash, subject_key, item_order, assessment_name, category, weight_percent, score_percent)\nVALUES (?, ?, ?, ?, ?, ?, ?)\n", assessments, assessments.size(), (statement, item) -> {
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
        return this.jdbc.update("DELETE FROM gpa_courses WHERE student_hash = ? AND subject_key = ?", new Object[]{studentHash, subjectKey});
    }

    private record CourseRow(String subject, BigDecimal target, Instant updatedAt) {
    }

    public record StoredCourse(String subject, BigDecimal target, List<GpaCalculatorService.Assessment> assessments, Instant updatedAt) {
        public StoredCourse {
            assessments = List.copyOf(assessments);
        }
    }

    public record CourseSummary(String subject, Instant updatedAt) {
    }
}
