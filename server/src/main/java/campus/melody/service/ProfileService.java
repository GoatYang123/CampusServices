package campus.melody.service;

import campus.melody.web.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.List;

@Service
public class ProfileService {
    private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");
    private final JdbcTemplate jdbc;

    public ProfileService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ProfileView get(String studentHash) {
        List<LocalDate> profileDates = jdbc.query(
                "SELECT birth_date FROM student_profiles WHERE student_hash = ?",
                (rs, rowNum) -> {
                    var date = rs.getDate(1);
                    return date == null ? null : date.toLocalDate();
                }, studentHash);
        LocalDate birthDate = profileDates.stream().findFirst().orElseGet(() -> {
            List<LocalDate> registeredDates = jdbc.query(
                    "SELECT birth_date FROM student_registrations WHERE student_hash = ?",
                    (rs, rowNum) -> {
                    var date = rs.getDate(1);
                    return date == null ? null : date.toLocalDate();
                }, studentHash);
            return registeredDates.stream().findFirst().orElse(null);
        });
        List<String> signatures = jdbc.queryForList(
                "SELECT signature FROM student_profiles WHERE student_hash = ?", String.class, studentHash);
        String signature = signatures.stream().findFirst().orElse("");
        Integer age = birthDate == null ? null : Period.between(birthDate, LocalDate.now(CAMPUS_ZONE)).getYears();
        return new ProfileView(age, birthDate, signature);
    }

    @Transactional
    public ProfileView save(String studentHash, LocalDate birthDate, String rawSignature) {
        if (birthDate != null && (birthDate.isAfter(LocalDate.now(CAMPUS_ZONE))
                || birthDate.isBefore(EARLIEST_BIRTH_DATE))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Enter a valid birth date that is not in the future / 请输入有效且不晚于今天的生日");
        }
        String signature = rawSignature == null ? "" : rawSignature.strip().replaceAll("\\s+", " ");
        if (signature.codePointCount(0, signature.length()) > 160) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Signature is limited to 160 characters / 个性签名最多 160 个字符");
        }
        jdbc.update("""
                MERGE INTO student_profiles (student_hash, birth_date, signature, updated_at)
                KEY(student_hash) VALUES (?, ?, ?, CURRENT_TIMESTAMP)
                """, studentHash, birthDate, signature);
        return get(studentHash);
    }

    public void remove(String studentHash) {
        jdbc.update("DELETE FROM student_profiles WHERE student_hash = ?", studentHash);
    }

    public record ProfileView(Integer age, LocalDate birthDate, String signature) {
    }
}
