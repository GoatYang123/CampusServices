/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.http.HttpStatus
 *  org.springframework.http.ResponseEntity
 *  org.springframework.http.converter.HttpMessageNotReadableException
 *  org.springframework.web.bind.annotation.DeleteMapping
 *  org.springframework.web.bind.annotation.ExceptionHandler
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.PutMapping
 *  org.springframework.web.bind.annotation.RequestBody
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RequestParam
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.service.GpaCalculatorService;
import campus.melody.service.GpaGradeService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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

@RestController
@RequestMapping(value={"/api/gpa"})
public class GpaController {
    private final GpaCalculatorService calculator;
    private final GpaGradeService grades;

    public GpaController(GpaCalculatorService calculator, GpaGradeService grades) {
        this.calculator = calculator;
        this.grades = grades;
    }

    @PostMapping(value={"/calculate"})
    public Map<String, Object> calculate(@RequestBody GpaRequest request) {
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "\u8bf7\u6c42\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a / Request body is required");
        }
        return ApiResponse.ok(this.calculator.calculate(request.subject(), request.target(), request.assessments()));
    }

    @GetMapping(value={"/courses"})
    public Map<String, Object> courses(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(this.grades.listCourses(student.hash()));
    }

    @GetMapping(value={"/course"})
    public Map<String, Object> course(@RequestParam(name="subject") String subject, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(this.grades.loadCourse(student.hash(), subject).orElse(null));
    }

    @PutMapping(value={"/course"})
    public Map<String, Object> save(@RequestBody GpaRequest request, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "\u8bf7\u6c42\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a / Request body is required");
        }
        return ApiResponse.ok(this.grades.saveCourse(student.hash(), request.subject(), request.target(), request.assessments()));
    }

    @DeleteMapping(value={"/course"})
    public Map<String, Object> delete(@RequestParam(name="subject") String subject, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        this.grades.deleteCourse(student.hash(), subject);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @ExceptionHandler(value={HttpMessageNotReadableException.class})
    ResponseEntity<Map<String, Object>> handleUnreadable() {
        return ResponseEntity.badRequest().body(Map.of("success", false, "message", "\u5206\u6570\u6216\u6743\u91cd\u683c\u5f0f\u4e0d\u6b63\u786e\uff0c\u8bf7\u53ea\u8f93\u5165\u6709\u6548\u6570\u5b57 / Invalid number or request format"));
    }

    public record GpaRequest(String subject, BigDecimal target, List<GpaCalculatorService.Assessment> assessments) {
    }
}
