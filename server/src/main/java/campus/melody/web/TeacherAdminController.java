package campus.melody.web;

import campus.melody.repository.OperationLogRepository;
import campus.melody.service.TeacherService;
import campus.melody.service.VolunteerService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin")
public class TeacherAdminController {
    private final TeacherService teachers;
    private final VolunteerService volunteers;
    private final OperationLogRepository logs;

    public TeacherAdminController(TeacherService teachers, VolunteerService volunteers, OperationLogRepository logs) {
        this.teachers = teachers;
        this.volunteers = volunteers;
        this.logs = logs;
    }

    @GetMapping("/teachers")
    public Map<String, Object> list(HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(teachers.list());
    }

    @PostMapping("/teachers")
    public Map<String, Object> addTeacher(@Valid @RequestBody TeacherRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String name = teachers.add(request.name());
        logs.add(admin, "添加教师 / Added teacher", name);
        return ApiResponse.ok(Map.of("name", name));
    }

    @PostMapping("/teachers/batch")
    public Map<String, Object> batchTeachers(@Valid @RequestBody TeacherBatchRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        if (!"DELETE".equals(request.action())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Only batch delete is supported / 仅支持批量删除");
        }
        if (request.names() == null || request.names().isEmpty() || request.names().size() > 200) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Select 1–200 teachers / 请选择 1–200 位教师");
        }
        int deleted = teachers.removeBatch(request.names());
        logs.add(admin, "批量删除教师 / Batch teacher delete", "Deleted " + deleted + " teachers");
        return ApiResponse.ok(Map.of("deleted", deleted));
    }

    @PostMapping(value="/teachers/import", consumes="multipart/form-data")
    public Map<String, Object> importTeachers(@RequestParam("file") MultipartFile file, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String filename = file.getOriginalFilename();
        if (file.isEmpty() || filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose a non-empty UTF-8 TXT file / 请选择非空的 UTF-8 TXT 文件");
        }
        if (file.getSize() > 1_000_000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "TXT files are limited to 1 MB / TXT 文件不能超过 1 MB");
        }
        List<String> lines = decodeUtf8(file).lines().toList();
        if (lines.size() > 5000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Each import is limited to 5,000 rows / 每次最多导入 5,000 行");
        }
        TeacherService.TeacherImportResult result = teachers.importNames(lines);
        logs.add(admin, "批量导入教师 / Batch teacher import", "Added " + result.addedCount() + ", duplicates skipped " + result.duplicateCount());
        return ApiResponse.ok(result);
    }

    @PatchMapping("/teacher-password")
    public Map<String, Object> updateTeacherPassword(@Valid @RequestBody TeacherPasswordRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        teachers.updatePassword(request.newPassword(), request.confirmPassword());
        logs.add(admin, "更新教师统一密码", "Teacher credentials");
        return ApiResponse.ok(Map.of("updated", true));
    }

    @DeleteMapping("/teachers/{name}")
    public Map<String, Object> removeTeacher(@PathVariable String name, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        if (!teachers.remove(name)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Teacher not found / 未找到该教师");
        }
        logs.add(admin, "删除教师 / Removed teacher", name);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    @PatchMapping("/students/volunteer")
    public Map<String, Object> setVolunteerAccess(@Valid @RequestBody VolunteerAccessRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String student = volunteers.setStudentAccess(request.name(), request.enabled(), admin);
        logs.add(admin, request.enabled() ? "授予志愿任务权限" : "收回志愿任务权限", student);
        return ApiResponse.ok(Map.of("name", student, "volunteer", request.enabled()));
    }

    private static String decodeUtf8(MultipartFile file) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (CharacterCodingException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "The TXT file must use UTF-8 encoding / TXT 文件必须使用 UTF-8 编码");
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the uploaded file / 无法读取上传文件，请稍后重试");
        }
    }

    public record TeacherRequest(@NotBlank(message="Teacher name is required / 教师姓名不能为空") @Size(max=80, message="Teacher names are limited to 80 characters / 教师姓名最多 80 个字符") String name) {}

    public record TeacherBatchRequest(List<String> names, @NotBlank(message="Batch action is required / 请选择批量操作") String action) {}

    public record TeacherPasswordRequest(
        @NotBlank(message="New teacher password is required / 请输入新的教师密码") @Size(min=8, max=128, message="教师密码须为 8–128 个字符") String newPassword,
        @NotBlank(message="Password confirmation is required / 请再次输入教师密码") @Size(max=128) String confirmPassword) {}

    public record VolunteerAccessRequest(
        @NotBlank(message="Student name is required / 学生姓名不能为空") @Size(max=80, message="Student names are limited to 80 characters / 学生姓名最多 80 个字符") String name,
        @NotNull(message="Volunteer permission is required / 请指定志愿权限") Boolean enabled) {}
}
