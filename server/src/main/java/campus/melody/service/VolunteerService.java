package campus.melody.service;

import campus.melody.model.VolunteerTask;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.VolunteerRepository;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class VolunteerService {
    private final VolunteerRepository volunteers;
    private final StudentService students;
    private final HashService hashes;
    private final OperationLogRepository logs;

    public VolunteerService(VolunteerRepository volunteers, StudentService students,
        HashService hashes, OperationLogRepository logs) {
        this.volunteers = volunteers;
        this.students = students;
        this.hashes = hashes;
        this.logs = logs;
    }

    public List<VolunteerTask> list() {
        return volunteers.findAll();
    }

    public VolunteerTask create(HttpSession session, String title, String description,
        LocalDate serviceDate, BigDecimal durationHours, String reward) {
        AuthSupport.StudentIdentity operator = requireOperator(session);
        if (title == null || title.isBlank() || title.strip().length() > 120) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Project title is required and limited to 120 characters / 项目名称必填且最多 120 个字符");
        }
        if (description == null || description.length() > 2000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Description is limited to 2000 characters / 项目说明最多 2000 个字符");
        }
        if (serviceDate == null || serviceDate.isBefore(LocalDate.now(ZoneId.of("Asia/Shanghai")))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Service date cannot be in the past / 服务日期不能早于今天");
        }
        if (durationHours == null || durationHours.signum() <= 0 || durationHours.compareTo(BigDecimal.valueOf(1000)) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Duration must be between 0 and 1000 hours / 志愿时长必须在 0–1000 小时之间");
        }
        if (reward == null || !List.of("CUSTOM", "NONE").contains(reward)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose custom or no reward / 请选择自定义或无奖励");
        }
        long id = volunteers.insert(title.strip(), description.strip(), serviceDate, durationHours, reward, operator.name());
        logs.add(operator.name(), "发布志愿任务 / Published volunteer task", "#" + id + " " + title.strip());
        return volunteers.findAll().stream().filter(task -> task.id() == id).findFirst().orElseThrow();
    }

    public void delete(HttpSession session, long id) {
        AuthSupport.StudentIdentity operator = requireOperator(session);
        if (!volunteers.delete(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Volunteer task not found / 未找到志愿任务");
        }
        logs.add(operator.name(), "删除志愿任务 / Deleted volunteer task", "Volunteer task / 志愿任务 #" + id);
    }

    public boolean canOperate(HttpSession session) {
        if (session.getAttribute("TEACHER_NAME") != null) return true;
        AuthSupport.StudentIdentity student = AuthSupport.optionalStudent(session);
        return student != null && volunteers.hasStudentAccess(student.hash());
    }

    public String setStudentAccess(String name, boolean enabled, String admin) {
        String student = students.authenticate(name).orElseThrow(() -> new BusinessException(
            HttpStatus.NOT_FOUND, "Student not found on the roster / 学生名单中不存在该学生"));
        String hash = hashes.studentHash(student);
        volunteers.setStudentAccess(hash, student, enabled, admin);
        return student;
    }

    public void revokeStudentAccess(String studentHash) {
        volunteers.revokeStudentAccess(studentHash);
    }

    private AuthSupport.StudentIdentity requireOperator(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        if (!canOperate(session)) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                "Teacher or authorized student access is required / 仅教师和被授权的学生可以操作志愿任务");
        }
        return student;
    }
}
