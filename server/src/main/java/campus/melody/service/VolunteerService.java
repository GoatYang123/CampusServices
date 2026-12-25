package campus.melody.service;

import campus.melody.model.VolunteerParticipation;
import campus.melody.model.VolunteerTask;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.VolunteerRepository;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VolunteerService {
    private final VolunteerRepository volunteers;
    private final StudentService students;
    private final HashService hashes;
    private final OperationLogRepository logs;
    private final DeploymentPrivileges privileges;

    public VolunteerService(VolunteerRepository volunteers, StudentService students,
        HashService hashes, OperationLogRepository logs, DeploymentPrivileges deploymentPrivileges) {
        this.volunteers = volunteers;
        this.students = students;
        this.hashes = hashes;
        this.logs = logs;
        this.privileges = deploymentPrivileges;
    }

    public List<VolunteerTask> list(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.optionalStudent(session);
        return volunteers.findAll().stream().map(task -> new VolunteerTask(
            task.id(), task.title(), task.description(), task.serviceDate(), task.durationHours(), task.reward(),
            task.authorName(), task.authorHash(), task.capacity(), task.confirmedCount(),
            student == null ? null : volunteers.findMyStatus(task.id(), student.hash()), task.createdAt())).toList();
    }

    public VolunteerTask create(HttpSession session, String title, String description,
        LocalDate serviceDate, BigDecimal durationHours, String reward, String customReward, Integer capacity) {
        AuthSupport.StudentIdentity operator = requireOperator(session);
        if (title == null || title.isBlank() || title.strip().length() > 120) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Project title is required and limited to 120 characters / 项目名称必填且最多 120 个字符");
        }
        if (description != null && description.length() > 2000) {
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
        if (capacity == null || capacity < 1 || capacity > 10000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Capacity must be between 1 and 10,000 / 项目人数必须在 1–10000 人之间");
        }
        String savedReward = "NONE";
        if ("CUSTOM".equals(reward)) {
            if (customReward == null || customReward.isBlank() || customReward.strip().length() > 120) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Enter a custom reward within 120 characters / 请填写不超过 120 个字符的自定义奖励");
            }
            savedReward = customReward.strip();
        }
        long id = volunteers.insert(title.strip(), description == null ? "" : description.strip(), serviceDate, durationHours, savedReward, operator.name(), operator.hash(), capacity);
        logs.add(operator.name(), "发布志愿任务 / Published volunteer task", "#" + id + " " + title.strip());
        return volunteers.findAll().stream().filter(task -> task.id() == id).findFirst().orElseThrow();
    }

    public void delete(HttpSession session, long id) {
        AuthSupport.StudentIdentity operator = requireOperator(session);
        VolunteerTask task = volunteers.findById(id);
        if (task == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Volunteer task not found / 未找到志愿任务");
        }
        boolean developer = this.privileges.canMaintainAnyVolunteerTask(operator.name());
        // 发布者可删除本人任务，指定维护人员可维护全部任务。
        if (!developer && !operator.hash().equals(task.authorHash())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You can only delete tasks you created / 你只能删除自己创建的志愿任务");
        }
        if (!volunteers.delete(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Volunteer task not found / 未找到志愿任务");
        }
        logs.add(operator.name(), "删除志愿任务 / Deleted volunteer task", "Volunteer task / 志愿任务 #" + id);
    }

    @Transactional
    public synchronized VolunteerParticipation signup(HttpSession session, long taskId) {
        AuthSupport.StudentIdentity student = requireStudentParticipant(session);
        VolunteerTask task = volunteers.findById(taskId);
        if (task == null) throw new BusinessException(HttpStatus.NOT_FOUND, "Volunteer task not found / 未找到志愿任务");
        if (task.serviceDate().isBefore(LocalDate.now(ZoneId.of("Asia/Shanghai")))) {
            throw new BusinessException(HttpStatus.CONFLICT, "This project has ended / 该项目已结束");
        }
        if (volunteers.findMyStatus(taskId, student.hash()) != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "You already joined this project / 你已报名或加入该项目候补");
        }
        boolean waitlist = task.confirmedCount() >= task.capacity();
        String status = waitlist ? "WAITLIST" : "CONFIRMED";
        int position = waitlist ? volunteers.nextWaitlistPosition(taskId) : 0;
        return volunteers.insertParticipation(taskId, student.hash(), student.name(), status, position);
    }

    @Transactional
    public synchronized void cancelParticipation(HttpSession session, long taskId) {
        AuthSupport.StudentIdentity student = requireStudentParticipant(session);
        VolunteerParticipation participation = volunteers.findParticipants(taskId).stream()
            .filter(item -> item.studentHash().equals(student.hash())).findFirst()
            .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "You have not joined this project / 你尚未报名该项目"));
        if ("WAITLIST".equals(participation.status())) {
            volunteers.cancelParticipation(participation.id(), student.hash());
            return;
        }
        Instant last = volunteers.lastCancellation(student.hash());
        if (last != null && last.plus(180, ChronoUnit.DAYS).isAfter(Instant.now())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                "You can cancel participation once every 180 days / 每 180 天只能取消一次志愿参与，请稍后再试");
        }
        if (!volunteers.cancelParticipation(participation.id(), student.hash())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Could not cancel participation / 无法取消本次参与");
        }
        volunteers.recordCancellation(student.hash());
        volunteers.promoteNextWaitlist(taskId);
    }

    public List<VolunteerParticipation> participants(HttpSession session, long taskId) {
        requireOwnTeacherTask(session, taskId);
        return volunteers.findParticipants(taskId);
    }

    @Transactional
    public synchronized void removeParticipant(HttpSession session, long participationId) {
        VolunteerParticipation participation = volunteers.findParticipantById(participationId);
        if (participation == null || !List.of("CONFIRMED", "WAITLIST").contains(participation.status())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Participant not found / 未找到该报名记录");
        }
        requireOwnTeacherTask(session, participation.taskId());
        if (!volunteers.cancelParticipation(participationId, participation.studentHash())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Could not remove participant / 无法移除该参与者");
        }
        volunteers.promoteNextWaitlist(participation.taskId());
    }

    private void requireOwnTeacherTask(HttpSession session, long taskId) {
        AuthSupport.StudentIdentity teacher = requireStudentParticipantAsTeacher(session);
        VolunteerTask task = volunteers.findById(taskId);
        if (task == null) throw new BusinessException(HttpStatus.NOT_FOUND, "未找到志愿任务");
        if (!teacher.hash().equals(task.authorHash())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You can only manage participants in your own projects / 你只能管理本人项目的报名名单");
        }
    }

    private AuthSupport.StudentIdentity requireStudentParticipantAsTeacher(HttpSession session) {
        requireTeacher(session);
        return AuthSupport.requireStudent(session);
    }

    private AuthSupport.StudentIdentity requireStudentParticipant(HttpSession session) {
        if (session.getAttribute("TEACHER_NAME") != null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only students can join volunteer projects / 仅学生可以报名志愿项目");
        }
        return AuthSupport.requireStudent(session);
    }

    private void requireTeacher(HttpSession session) {
        if (session.getAttribute("TEACHER_NAME") == null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Teacher access is required / 仅教师可以管理报名名单");
        }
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
