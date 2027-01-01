package campus.melody.service;

import campus.melody.web.BusinessException;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class TeacherService {
    private final JdbcTemplate jdbc;
    private final String defaultPassword;

    public TeacherService(JdbcTemplate jdbc, @Value("${campus.teacher.password:}") String defaultPassword) {
        this.jdbc = jdbc;
        this.defaultPassword = defaultPassword;
    }

    @Value("${campus.local-preview:false}")
    private boolean localPreview;

    @PostConstruct
    void checkConfiguration() {
        if (this.defaultPassword == null || this.defaultPassword.isBlank()) {
            throw new IllegalStateException("CAMPUS_TEACHER_PASSWORD must be configured before startup");
        }
        if (!localPreview && "local-teacher-password".equals(defaultPassword)) {
            throw new IllegalStateException("The demo teacher password is for local preview only");
        }
    }

    public Optional<String> authenticate(String name, String password) {
        String normalized = NameNormalizer.normalize(name);
        boolean passwordMatches = password != null && MessageDigest.isEqual(
            defaultPassword.getBytes(StandardCharsets.UTF_8), password.getBytes(StandardCharsets.UTF_8));
        if (!passwordMatches || normalized.isBlank()) return Optional.empty();
        List<String> teachers = jdbc.queryForList("SELECT name FROM teachers WHERE normalized_name = ?", String.class, normalized);
        return teachers.stream().findFirst();
    }

    public List<String> list() {
        return jdbc.queryForList("SELECT name FROM teachers ORDER BY name", String.class);
    }

    public String add(String rawName) {
        String name = rawName == null ? "" : rawName.strip();
        String normalized = NameNormalizer.normalize(name);
        if (normalized.isEmpty() || name.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Teacher name is required and limited to 80 characters / 教师姓名必填且最多 80 个字符");
        }
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM teachers WHERE normalized_name = ?", Integer.class, normalized);
        if (existing != null && existing > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "This teacher is already on the roster / 该教师已在名单中");
        }
        jdbc.update("INSERT INTO teachers (name, normalized_name) VALUES (?, ?)", name, normalized);
        return name;
    }

    public int removeBatch(List<String> names) {
        int removed = 0;
        for (String name : new LinkedHashSet<>(names)) {
            if (remove(name)) removed++;
        }
        return removed;
    }

    public TeacherImportResult importNames(List<String> source) {
        Set<String> names = new LinkedHashSet<>();
        List<String> duplicates = new ArrayList<>();
        int added = 0;
        for (String raw : source) {
            String name = raw == null ? "" : raw.strip();
            String normalized = NameNormalizer.normalize(name);
            if (normalized.isEmpty()) continue;
            if (name.length() > 80) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Teacher names are limited to 80 characters / 教师姓名最多 80 个字符");
            }
            if (!names.add(normalized) || jdbc.queryForObject(
                "SELECT COUNT(*) FROM teachers WHERE normalized_name = ?", Integer.class, normalized) > 0) {
                duplicates.add(name);
                continue;
            }
            jdbc.update("INSERT INTO teachers (name, normalized_name) VALUES (?, ?)", name, normalized);
            added++;
        }
        return new TeacherImportResult(added, duplicates.size(), duplicates);
    }

    public boolean remove(String name) {
        return jdbc.update("DELETE FROM teachers WHERE normalized_name = ?", NameNormalizer.normalize(name)) == 1;
    }

    public record TeacherImportResult(int addedCount, int duplicateCount, List<String> duplicateNames) {}
}
