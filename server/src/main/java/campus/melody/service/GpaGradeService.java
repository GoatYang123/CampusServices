package campus.melody.service;

import campus.melody.repository.GpaGradeRepository;
import campus.melody.repository.GpaGradeRepository.CourseSummary;
import campus.melody.service.GpaCalculatorService.Assessment;
import campus.melody.service.GpaCalculatorService.Result;
import campus.melody.web.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class GpaGradeService {
    private final GpaCalculatorService calculator;
    private final GpaGradeRepository grades;

    public GpaGradeService(GpaCalculatorService calculator, GpaGradeRepository grades) {
        this.calculator = calculator;
        this.grades = grades;
    }

    public List<CourseSummary> listCourses(String studentHash) {
        return grades.listCourses(studentHash);
    }

    public Optional<LoadedCourse> loadCourse(String studentHash, String subject) {
        String cleanSubject = requireSubject(subject);
        return grades.findCourse(studentHash, subjectKey(cleanSubject)).map(course -> new LoadedCourse(
                course.subject(), course.target(), course.assessments(), course.updatedAt(),
                calculator.calculate(course.subject(), course.target(), course.assessments())));
    }

    @Transactional
    public SaveResult saveCourse(String studentHash, String subject, BigDecimal target, List<Assessment> assessments) {
        Result calculation = calculator.calculate(subject, target, assessments);
        List<Assessment> cleanItems = assessments.stream().map(item -> new Assessment(
                item.name().strip(), item.category(), item.weight(), item.score())).toList();
        Instant savedAt = Instant.now();
        grades.replaceCourse(studentHash, subjectKey(calculation.subject()), calculation.subject(),
                target, cleanItems, savedAt);
        return new SaveResult(savedAt, calculation);
    }

    @Transactional
    public void deleteCourse(String studentHash, String subject) {
        String subjectKey = subjectKey(requireSubject(subject));
        if (grades.deleteCourse(studentHash, subjectKey) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "未找到这门已保存课程 / Saved course not found");
        }
    }

    private static String requireSubject(String rawSubject) {
        String subject = rawSubject == null ? "" : rawSubject.strip();
        if (subject.isEmpty() || subject.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "课程名称不能为空，且不能超过 80 个字符 / Enter a subject name (max. 80 characters)");
        }
        return subject;
    }

    private static String subjectKey(String subject) {
        return subject.strip().toLowerCase(Locale.ROOT);
    }

    public record LoadedCourse(String subject, BigDecimal target, List<Assessment> assessments,
                               Instant updatedAt, Result calculation) {
        public LoadedCourse {
            assessments = List.copyOf(assessments);
        }
    }

    public record SaveResult(Instant savedAt, Result calculation) {
    }
}
