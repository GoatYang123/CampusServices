package campus.melody.service;

import campus.melody.web.BusinessException;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.nio.file.attribute.PosixFilePermission;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class TeacherService {
    private final JdbcTemplate jdbc;
    private final String defaultPassword;
    private final String passwordFile;
    private volatile String currentPassword;

    public TeacherService(JdbcTemplate jdbc, @Value("${campus.teacher.password:}") String defaultPassword,
        @Value("${campus.teacher.password-file:}") String passwordFile) {
        this.jdbc = jdbc;
        this.defaultPassword = defaultPassword;
        this.passwordFile = passwordFile == null ? "" : passwordFile.strip();
        this.currentPassword = defaultPassword;
    }

    @PostConstruct
    void checkConfiguration() {
        if (this.defaultPassword == null || this.defaultPassword.isBlank()) {
            throw new IllegalStateException("CAMPUS_TEACHER_PASSWORD must be configured before startup");
        }
        if (!this.passwordFile.isBlank() && Files.exists(Path.of(this.passwordFile))) {
            try {
                this.currentPassword = Files.readString(Path.of(this.passwordFile), StandardCharsets.UTF_8).strip();
            } catch (IOException ex) {
                throw new IllegalStateException("Could not read the teacher password file", ex);
            }
        }
        if (this.currentPassword == null || this.currentPassword.isBlank()) {
            throw new IllegalStateException("The teacher password file must not be empty");
        }
    }

    public synchronized void updatePassword(String newPassword, String confirmation) {
        if (this.passwordFile.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "未配置 CAMPUS_TEACHER_PASSWORD_FILE，无法统一修改教师密码");
        }
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 8 || newPassword.length() > 128) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "教师密码须为 8–128 个字符");
        }
        if (!newPassword.equals(confirmation)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "两次输入的教师密码不一致");
        }
        Path target = Path.of(this.passwordFile).toAbsolutePath();
        try {
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(target.getParent(), "teacher-password", ".tmp");
            try {
                Files.writeString(temporary, newPassword + System.lineSeparator(), StandardCharsets.UTF_8);
                setOwnerOnly(temporary);
                try {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
                setOwnerOnly(target);
                this.currentPassword = newPassword;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "无法保存教师统一密码，请稍后重试");
        }
    }

    private static void setOwnerOnly(Path path) {
        try {
            Files.setPosixFilePermissions(path, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows 使用当前服务账户的默认文件权限。
        }
    }

    public Optional<String> authenticate(String name, String password) {
        String normalized = NameNormalizer.normalize(name);
        boolean passwordMatches = password != null && MessageDigest.isEqual(
            this.currentPassword.getBytes(StandardCharsets.UTF_8), password.getBytes(StandardCharsets.UTF_8));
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
