/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 *  org.springframework.transaction.annotation.Transactional
 */
package campus.melody.service;

import campus.melody.repository.GpaGradeRepository;
import campus.melody.service.GpaCalculatorService;
import campus.melody.web.BusinessException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GpaGradeService {
    private final GpaCalculatorService calculator;
    private final GpaGradeRepository grades;

    public GpaGradeService(GpaCalculatorService calculator, GpaGradeRepository grades) {
        this.calculator = calculator;
        this.grades = grades;
    }

    public List<GpaGradeRepository.CourseSummary> listCourses(String studentHash) {
        return this.grades.listCourses(studentHash);
    }

    public Optional<LoadedCourse> loadCourse(String studentHash, String subject) {
        String cleanSubject = GpaGradeService.requireSubject(subject);
        return this.grades.findCourse(studentHash, GpaGradeService.subjectKey(cleanSubject)).map(course -> new LoadedCourse(course.subject(), course.target(), course.assessments(), course.updatedAt(), this.calculator.calculate(course.subject(), course.target(), course.assessments())));
    }

    @Transactional
    public SaveResult saveCourse(String studentHash, String subject, BigDecimal target, List<GpaCalculatorService.Assessment> assessments) {
        GpaCalculatorService.Result calculation = this.calculator.calculate(subject, target, assessments);
        List<GpaCalculatorService.Assessment> cleanItems = assessments.stream().map(item -> new GpaCalculatorService.Assessment(item.name().strip(), item.category(), item.weight(), item.score())).toList();
        Instant savedAt = Instant.now();
        this.grades.replaceCourse(studentHash, GpaGradeService.subjectKey(calculation.subject()), calculation.subject(), target, cleanItems, savedAt);
        return new SaveResult(savedAt, calculation);
    }

    @Transactional
    public void deleteCourse(String studentHash, String subject) {
        String subjectKey = GpaGradeService.subjectKey(GpaGradeService.requireSubject(subject));
        if (this.grades.deleteCourse(studentHash, subjectKey) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "\u672a\u627e\u5230\u8fd9\u95e8\u5df2\u4fdd\u5b58\u8bfe\u7a0b / Saved course not found");
        }
    }

    private static String requireSubject(String rawSubject) {
        String subject;
        String string = subject = rawSubject == null ? "" : rawSubject.strip();
        if (subject.isEmpty() || subject.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "\u8bfe\u7a0b\u540d\u79f0\u4e0d\u80fd\u4e3a\u7a7a\uff0c\u4e14\u4e0d\u80fd\u8d85\u8fc7 80 \u4e2a\u5b57\u7b26 / Enter a subject name (max. 80 characters)");
        }
        return subject;
    }

    private static String subjectKey(String subject) {
        return subject.strip().toLowerCase(Locale.ROOT);
    }

    public record SaveResult(Instant savedAt, GpaCalculatorService.Result calculation) {
    }

    public record LoadedCourse(String subject, BigDecimal target, List<GpaCalculatorService.Assessment> assessments, Instant updatedAt, GpaCalculatorService.Result calculation) {
        public LoadedCourse {
            assessments = List.copyOf(assessments);
        }
    }
}
