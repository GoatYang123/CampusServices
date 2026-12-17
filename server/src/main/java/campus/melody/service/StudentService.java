package campus.melody.service;

import campus.melody.web.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class StudentService {
    private final Path studentsFile;
    private final HashService hashService;
    private volatile Map<String, String> studentsByHash = Map.of();
    private long lastModified = Long.MIN_VALUE;

    public StudentService(@Value("${campus.students-file}") Path studentsFile,
                          HashService hashService) throws IOException {
        this.studentsFile = studentsFile.toAbsolutePath().normalize();
        this.hashService = hashService;
        reload();
    }

    public synchronized void reload() throws IOException {
        if (!Files.isRegularFile(studentsFile)) {
            throw new IOException("Student roster not found / 找不到学生名单：" + studentsFile);
        }
        List<String> lines = Files.readAllLines(studentsFile, StandardCharsets.UTF_8);
        Map<String, String> loaded = new LinkedHashMap<>();
        int lineNumber = 0;
        for (String rawLine : lines) {
            lineNumber++;
            String name = rawLine.strip().replace("\uFEFF", "");
            if (name.isEmpty() || name.startsWith("#")) {
                continue;
            }
            validateName(name);
            String hash = hashService.studentHash(name);
            String previous = loaded.putIfAbsent(hash, name);
            if (previous != null && !previous.equals(name)) {
                throw new IOException("Duplicate normalized name on line " + lineNumber
                        + " / 学生名单第 " + lineNumber + " 行规范化后重复：" + name);
            }
        }
        if (loaded.isEmpty()) {
            throw new IOException("Student roster is empty / 学生名单为空，请每行填写一个学生姓名");
        }
        studentsByHash = Collections.unmodifiableMap(loaded);
        lastModified = Files.getLastModifiedTime(studentsFile).toMillis();
    }

    public Optional<String> authenticate(String rawName) {
        reloadWhenChanged();
        return Optional.ofNullable(studentsByHash.get(hashService.studentHash(rawName)));
    }

    public int count() {
        reloadWhenChanged();
        return studentsByHash.size();
    }

    public List<String> list() {
        reloadWhenChanged();
        return List.copyOf(studentsByHash.values());
    }

    public synchronized String add(String rawName) {
        reloadWhenChanged();
        String name = cleanName(rawName);
        validateName(name);
        String hash = hashService.studentHash(name);
        if (studentsByHash.containsKey(hash)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "This student is already on the roster / 该学生已在名单中");
        }
        List<String> updated = new ArrayList<>(studentsByHash.values());
        updated.add(name);
        writeRoster(updated);
        return name;
    }

    public synchronized BatchAddResult addBatch(List<String> rawNames) {
        reloadWhenChanged();
        Map<String, String> updated = new LinkedHashMap<>(studentsByHash);
        List<String> addedNames = new ArrayList<>();
        List<String> duplicateNames = new ArrayList<>();
        for (String rawName : rawNames) {
            String name = cleanName(rawName);
            if (name.isEmpty() || name.startsWith("#")) {
                continue;
            }
            validateName(name);
            String hash = hashService.studentHash(name);
            if (updated.containsKey(hash)) {
                duplicateNames.add(name);
                continue;
            }
            updated.put(hash, name);
            addedNames.add(name);
        }
        if (!addedNames.isEmpty()) {
            writeRoster(List.copyOf(updated.values()));
        }
        return new BatchAddResult(addedNames, duplicateNames, updated.size());
    }

    public synchronized String remove(String rawName) {
        reloadWhenChanged();
        String hash = hashService.studentHash(rawName);
        String existing = studentsByHash.get(hash);
        if (existing == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND,
                    "Student not found / 未找到该学生");
        }
        if (studentsByHash.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "The roster must contain at least one student / 学生名单至少需要保留一人");
        }
        List<String> updated = studentsByHash.values().stream()
                .filter(name -> !hashService.studentHash(name).equals(hash))
                .toList();
        writeRoster(updated);
        return existing;
    }

    public record BatchAddResult(int addedCount, int duplicateCount, int studentCount,
                                 List<String> addedNames, List<String> duplicateNames) {
        public BatchAddResult(List<String> addedNames, List<String> duplicateNames, int studentCount) {
            this(addedNames.size(), duplicateNames.size(), studentCount, addedNames, duplicateNames);
        }

        public BatchAddResult {
            addedNames = List.copyOf(addedNames);
            duplicateNames = List.copyOf(duplicateNames);
        }
    }

    private void writeRoster(List<String> names) {
        Path temporary = null;
        try {
            Files.createDirectories(studentsFile.getParent());
            temporary = Files.createTempFile(studentsFile.getParent(), ".students-", ".tmp");
            List<String> lines = new ArrayList<>();
            lines.add("# Campus Melody student roster / 学生名单：每行一个姓名");
            lines.addAll(names);
            Files.write(temporary, lines, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, studentsFile, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, studentsFile, StandardCopyOption.REPLACE_EXISTING);
            }
            reload();
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not update the student roster / 学生名单写入失败，请稍后重试");
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响已完成的名单更新。
                }
            }
        }
    }

    static String cleanName(String rawName) {
        return rawName == null ? "" : rawName.strip().replace("\uFEFF", "").replaceAll("\\s+", " ");
    }

    static void validateName(String name) {
        if (name.isBlank() || name.contains("\r") || name.contains("\n")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Enter a valid student name / 请输入有效的学生姓名");
        }
        if (name.codePointCount(0, name.length()) > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Student names are limited to 80 characters / 学生姓名最多 80 个字符");
        }
    }

    private void reloadWhenChanged() {
        try {
            long currentModified = Files.getLastModifiedTime(studentsFile).toMillis();
            if (currentModified != lastModified) {
                synchronized (this) {
                    if (Files.getLastModifiedTime(studentsFile).toMillis() != lastModified) {
                        reload();
                    }
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Could not read the student roster / 学生名单读取失败，请检查文件和编码", ex);
        }
    }
}
