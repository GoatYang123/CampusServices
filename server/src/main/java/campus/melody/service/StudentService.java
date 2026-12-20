/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.service.HashService;
import campus.melody.web.BusinessException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class StudentService {
    private final Path studentsFile;
    private final HashService hashService;
    private volatile Map<String, String> studentsByHash = Map.of();
    private long lastModified = Long.MIN_VALUE;

    public StudentService(@Value(value="${campus.students-file}") Path studentsFile, HashService hashService) throws IOException {
        this.studentsFile = studentsFile.toAbsolutePath().normalize();
        this.hashService = hashService;
        this.reload();
    }

    public synchronized void reload() throws IOException {
        if (!Files.isRegularFile(this.studentsFile, new LinkOption[0])) {
            throw new IOException("Student roster not found / \u627e\u4e0d\u5230\u5b66\u751f\u540d\u5355\uff1a" + String.valueOf(this.studentsFile));
        }
        List<String> lines = Files.readAllLines(this.studentsFile, StandardCharsets.UTF_8);
        LinkedHashMap<String, String> loaded = new LinkedHashMap<String, String>();
        int lineNumber = 0;
        for (String rawLine : lines) {
            ++lineNumber;
            String name = rawLine.strip().replace("\ufeff", "");
            if (name.isEmpty() || name.startsWith("#")) continue;
            StudentService.validateName(name);
            String hash = this.hashService.studentHash(name);
            String previous = loaded.putIfAbsent(hash, name);
            if (previous == null || previous.equals(name)) continue;
            throw new IOException("Duplicate normalized name on line " + lineNumber + " / \u5b66\u751f\u540d\u5355\u7b2c " + lineNumber + " \u884c\u89c4\u8303\u5316\u540e\u91cd\u590d\uff1a" + name);
        }
        if (loaded.isEmpty()) {
            throw new IOException("Student roster is empty / \u5b66\u751f\u540d\u5355\u4e3a\u7a7a\uff0c\u8bf7\u6bcf\u884c\u586b\u5199\u4e00\u4e2a\u5b66\u751f\u59d3\u540d");
        }
        this.studentsByHash = Collections.unmodifiableMap(loaded);
        this.lastModified = Files.getLastModifiedTime(this.studentsFile, new LinkOption[0]).toMillis();
    }

    public Optional<String> authenticate(String rawName) {
        this.reloadWhenChanged();
        return Optional.ofNullable(this.studentsByHash.get(this.hashService.studentHash(rawName)));
    }

    public int count() {
        this.reloadWhenChanged();
        return this.studentsByHash.size();
    }

    public List<String> list() {
        this.reloadWhenChanged();
        return List.copyOf(this.studentsByHash.values());
    }

    public synchronized String add(String rawName) {
        this.reloadWhenChanged();
        String name = StudentService.cleanName(rawName);
        StudentService.validateName(name);
        String hash = this.hashService.studentHash(name);
        if (this.studentsByHash.containsKey(hash)) {
            throw new BusinessException(HttpStatus.CONFLICT, "This student is already on the roster / \u8be5\u5b66\u751f\u5df2\u5728\u540d\u5355\u4e2d");
        }
        ArrayList<String> updated = new ArrayList<String>(this.studentsByHash.values());
        updated.add(name);
        this.writeRoster(updated);
        return name;
    }

    public synchronized BatchAddResult addBatch(List<String> rawNames) {
        this.reloadWhenChanged();
        LinkedHashMap<String, String> updated = new LinkedHashMap<String, String>(this.studentsByHash);
        ArrayList<String> addedNames = new ArrayList<String>();
        ArrayList<String> duplicateNames = new ArrayList<String>();
        for (String rawName : rawNames) {
            String name = StudentService.cleanName(rawName);
            if (name.isEmpty() || name.startsWith("#")) continue;
            StudentService.validateName(name);
            String hash = this.hashService.studentHash(name);
            if (updated.containsKey(hash)) {
                duplicateNames.add(name);
                continue;
            }
            updated.put(hash, name);
            addedNames.add(name);
        }
        if (!addedNames.isEmpty()) {
            this.writeRoster(List.copyOf(updated.values()));
        }
        return new BatchAddResult(addedNames, duplicateNames, updated.size());
    }

    public synchronized String remove(String rawName) {
        this.reloadWhenChanged();
        String hash = this.hashService.studentHash(rawName);
        String existing = this.studentsByHash.get(hash);
        if (existing == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Student not found / \u672a\u627e\u5230\u8be5\u5b66\u751f");
        }
        if (this.studentsByHash.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "The roster must contain at least one student / \u5b66\u751f\u540d\u5355\u81f3\u5c11\u9700\u8981\u4fdd\u7559\u4e00\u4eba");
        }
        List<String> updated = this.studentsByHash.values().stream().filter(name -> !this.hashService.studentHash((String)name).equals(hash)).toList();
        this.writeRoster(updated);
        return existing;
    }

    /*
     * Enabled aggressive block sorting
     * Enabled unnecessary exception pruning
     * Enabled aggressive exception aggregation
     */
    private void writeRoster(List<String> names) {
        Path temporary = null;
        try {
            Files.createDirectories(this.studentsFile.getParent(), new FileAttribute[0]);
            temporary = Files.createTempFile(this.studentsFile.getParent(), ".students-", ".tmp", new FileAttribute[0]);
            ArrayList<String> lines22 = new ArrayList<String>();
            lines22.add("# Campus Melody student roster / \u5b66\u751f\u540d\u5355\uff1a\u6bcf\u884c\u4e00\u4e2a\u59d3\u540d");
            lines22.addAll(names);
            Files.write(temporary, lines22, StandardCharsets.UTF_8, new OpenOption[0]);
            try {
                Files.move(temporary, this.studentsFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, this.studentsFile, StandardCopyOption.REPLACE_EXISTING);
            }
            this.reload();
            if (temporary == null) return;
        }
        catch (IOException ex) {
            try {
                throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not update the student roster / \u5b66\u751f\u540d\u5355\u5199\u5165\u5931\u8d25\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5");
            }
            catch (Throwable throwable) {
                if (temporary == null) throw throwable;
                try {
                    Files.deleteIfExists(temporary);
                    throw throwable;
                }
                catch (IOException iOException) {
                    // empty catch block
                }
                throw throwable;
            }
        }
        try {
            Files.deleteIfExists(temporary);
            return;
        }
        catch (IOException lines22) {
            return;
        }
    }

    static String cleanName(String rawName) {
        return rawName == null ? "" : rawName.strip().replace("\ufeff", "").replaceAll("\\s+", " ");
    }

    static void validateName(String name) {
        if (name.isBlank() || name.contains("\r") || name.contains("\n")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Enter a valid student name / \u8bf7\u8f93\u5165\u6709\u6548\u7684\u5b66\u751f\u59d3\u540d");
        }
        if (name.codePointCount(0, name.length()) > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Student names are limited to 80 characters / \u5b66\u751f\u59d3\u540d\u6700\u591a 80 \u4e2a\u5b57\u7b26");
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private void reloadWhenChanged() {
        block6: {
            try {
                long currentModified = Files.getLastModifiedTime(this.studentsFile, new LinkOption[0]).toMillis();
                if (currentModified == this.lastModified) break block6;
                StudentService studentService = this;
                synchronized (studentService) {
                    if (Files.getLastModifiedTime(this.studentsFile, new LinkOption[0]).toMillis() != this.lastModified) {
                        this.reload();
                    }
                }
            }
            catch (IOException ex) {
                throw new IllegalStateException("Could not read the student roster / \u5b66\u751f\u540d\u5355\u8bfb\u53d6\u5931\u8d25\uff0c\u8bf7\u68c0\u67e5\u6587\u4ef6\u548c\u7f16\u7801", ex);
            }
        }
    }

    public record BatchAddResult(int addedCount, int duplicateCount, int studentCount, List<String> addedNames, List<String> duplicateNames) {
        public BatchAddResult(List<String> addedNames, List<String> duplicateNames, int studentCount) {
            this(addedNames.size(), duplicateNames.size(), studentCount, addedNames, duplicateNames);
        }

        public BatchAddResult {
            addedNames = List.copyOf(addedNames);
            duplicateNames = List.copyOf(duplicateNames);
        }
    }
}
