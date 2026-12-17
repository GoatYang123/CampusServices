package campus.melody.web;

import campus.melody.service.GpaCalculatorService;
import campus.melody.service.GpaCalculatorService.Assessment;
import campus.melody.service.GpaGradeService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/gpa")
public class GpaController {
    private final GpaCalculatorService calculator;
    private final GpaGradeService grades;

    public GpaController(GpaCalculatorService calculator, GpaGradeService grades) {
        this.calculator = calculator;
        this.grades = grades;
    }

    @PostMapping("/calculate")
    public Map<String, Object> calculate(@RequestBody GpaRequest request) {
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请求内容不能为空 / Request body is required");
        }
        return ApiResponse.ok(calculator.calculate(request.subject(), request.target(), request.assessments()));
    }

    @GetMapping("/courses")
    public Map<String, Object> courses(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(grades.listCourses(student.hash()));
    }

    @GetMapping("/course")
    public Map<String, Object> course(@RequestParam String subject, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(grades.loadCourse(student.hash(), subject).orElse(null));
    }

    @PutMapping("/course")
    public Map<String, Object> save(@RequestBody GpaRequest request, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请求内容不能为空 / Request body is required");
        }
        return ApiResponse.ok(grades.saveCourse(student.hash(), request.subject(), request.target(),
                request.assessments()));
    }

    @DeleteMapping("/course")
    public Map<String, Object> delete(@RequestParam String subject, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        grades.deleteCourse(student.hash(), subject);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> handleUnreadable() {
        return ResponseEntity.badRequest().body(Map.of("success", false, "message",
                "分数或权重格式不正确，请只输入有效数字 / Invalid number or request format"));
    }

    public record GpaRequest(String subject, BigDecimal target, List<Assessment> assessments) {
    }
}
