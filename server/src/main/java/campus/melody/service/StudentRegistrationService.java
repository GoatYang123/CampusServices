/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.dao.DuplicateKeyException
 *  org.springframework.http.HttpStatus
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.service.HashService;
import campus.melody.service.StudentService;
import campus.melody.web.BusinessException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StudentRegistrationService {
    private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");
    private final JdbcTemplate jdbc;
    private final StudentService students;
    private final HashService hashes;
    private final StudentPasswordService passwords;

    public StudentRegistrationService(JdbcTemplate jdbc, StudentService students, HashService hashes, StudentPasswordService passwords) {
        this.jdbc = jdbc;
        this.students = students;
        this.hashes = hashes;
        this.passwords = passwords;
    }

    public synchronized String register(String rawName, LocalDate birthDate, String password) {
        StudentRegistrationService.validateBirthDate(birthDate);
        String name = StudentService.cleanName(rawName);
        StudentService.validateName(name);
        if (this.students.authenticate(name).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "This name is already registered or on the roster / \u8be5\u59d3\u540d\u5df2\u6ce8\u518c\u6216\u5df2\u5728\u5b66\u751f\u540d\u5355\u4e2d");
        }
        String studentHash = this.hashes.studentHash(name);
        try {
            this.jdbc.update("INSERT INTO student_registrations (student_hash, student_name, birth_date, created_at)\nVALUES (?, ?, ?, ?)\n", new Object[]{studentHash, name, birthDate, Timestamp.from(Instant.now())});
        }
        catch (DuplicateKeyException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "This name has already been registered / \u8be5\u59d3\u540d\u5df2\u5b8c\u6210\u6ce8\u518c\uff0c\u8bf7\u76f4\u63a5\u767b\u5f55");
        }
        try {
            // Install the password before the new name becomes visible to roster login.
            this.passwords.create(studentHash, password);
            try {
                return this.students.add(name);
            } catch (RuntimeException ex) {
                this.passwords.remove(studentHash);
                throw ex;
            }
        }
        catch (RuntimeException ex) {
            this.jdbc.update("DELETE FROM student_registrations WHERE student_hash = ?", new Object[]{studentHash});
            throw ex;
        }
    }

    public synchronized void remove(String studentName) {
        this.passwords.remove(this.hashes.studentHash(studentName));
        this.jdbc.update("DELETE FROM student_registrations WHERE student_hash = ?", new Object[]{this.hashes.studentHash(studentName)});
    }

    private static void validateBirthDate(LocalDate birthDate) {
        if (birthDate == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Birth date is required / \u8bf7\u9009\u62e9\u751f\u65e5");
        }
        if (birthDate.isAfter(LocalDate.now(CAMPUS_ZONE))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Birth date cannot be in the future / \u751f\u65e5\u4e0d\u80fd\u665a\u4e8e\u4eca\u5929");
        }
        if (birthDate.isBefore(EARLIEST_BIRTH_DATE)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Enter a valid birth date / \u8bf7\u8f93\u5165\u6709\u6548\u7684\u751f\u65e5");
        }
    }
}
