package campus.melody.service;

import campus.melody.web.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

@Service
public class StudentRegistrationService {
    private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");

    private final JdbcTemplate jdbc;
    private final StudentService students;
    private final HashService hashes;

    public StudentRegistrationService(JdbcTemplate jdbc, StudentService students, HashService hashes) {
        this.jdbc = jdbc;
        this.students = students;
        this.hashes = hashes;
    }

    public synchronized String register(String rawName, LocalDate birthDate) {
        validateBirthDate(birthDate);
        String name = StudentService.cleanName(rawName);
        StudentService.validateName(name);
        if (students.authenticate(name).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "This name is already registered or on the roster / 该姓名已注册或已在学生名单中");
        }

        String studentHash = hashes.studentHash(name);
        try {
            jdbc.update("""
                    INSERT INTO student_registrations (student_hash, student_name, birth_date, created_at)
                    VALUES (?, ?, ?, ?)
                    """, studentHash, name, birthDate, Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "This name has already been registered / 该姓名已完成注册，请直接登录");
        }

        try {
            return students.add(name);
        } catch (RuntimeException ex) {
            jdbc.update("DELETE FROM student_registrations WHERE student_hash = ?", studentHash);
            throw ex;
        }
    }

    public void remove(String studentName) {
        jdbc.update("DELETE FROM student_registrations WHERE student_hash = ?", hashes.studentHash(studentName));
    }

    private static void validateBirthDate(LocalDate birthDate) {
        if (birthDate == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Birth date is required / 请选择生日");
        }
        if (birthDate.isAfter(LocalDate.now(CAMPUS_ZONE))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Birth date cannot be in the future / 生日不能晚于今天");
        }
        if (birthDate.isBefore(EARLIEST_BIRTH_DATE)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Enter a valid birth date / 请输入有效的生日");
        }
    }
}
