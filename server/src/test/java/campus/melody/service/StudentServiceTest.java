package campus.melody.service;

import campus.melody.web.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentServiceTest {
    @TempDir Path tempDir;
    private Path roster;
    private StudentService students;

    @BeforeEach
    void setUp() throws Exception {
        roster = tempDir.resolve("students.txt");
        Files.write(roster, java.util.List.of("张三", "李四"), StandardCharsets.UTF_8);
        HashService hashes = new HashService(tempDir.resolve("data"),
                "test-only-secret-key-with-at-least-32-characters");
        hashes.initialize();
        students = new StudentService(roster, hashes);
    }

    @Test
    void adminCanAddStudentAndTxtIsUpdatedImmediately() throws Exception {
        String added = students.add("  Test   User  ");
        assertThat(added).isEqualTo("Test User");
        assertThat(students.authenticate("test user")).contains("Test User");
        assertThat(students.list()).containsExactly("张三", "李四", "Test User");
        assertThat(Files.readString(roster)).contains("Test User");
        assertThat(students.count()).isEqualTo(3);
    }

    @Test
    void duplicateNormalizedNamesAreRejected() {
        students.add("Test User");
        assertThatThrownBy(() -> students.add("test   user"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).status())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(students.count()).isEqualTo(3);
    }

    @Test
    void adminCanRemoveStudentAndTxtIsUpdatedImmediately() throws Exception {
        students.remove("张三");
        assertThat(students.authenticate("张三")).isEmpty();
        assertThat(students.list()).containsExactly("李四");
        assertThat(Files.readString(roster)).doesNotContain("张三");
    }

    @Test
    void batchImportSkipsExistingAndNormalizedDuplicatesButKeepsNewNames() throws Exception {
        StudentService.BatchAddResult result = students.addBatch(List.of(
                "\uFEFF张三", "Test User", "test   user", "王五", "", "# comment", "Test User"));

        assertThat(result.addedCount()).isEqualTo(2);
        assertThat(result.duplicateCount()).isEqualTo(3);
        assertThat(result.studentCount()).isEqualTo(4);
        assertThat(result.addedNames()).containsExactly("Test User", "王五");
        assertThat(result.duplicateNames()).containsExactly("张三", "test user", "Test User");
        assertThat(students.list()).containsExactly("张三", "李四", "Test User", "王五");
        assertThat(Files.readString(roster)).contains("Test User").contains("王五");
    }

    @Test
    void duplicateOnlyBatchDoesNotRewriteRoster() throws Exception {
        String before = Files.readString(roster);
        StudentService.BatchAddResult result = students.addBatch(List.of("张三", " 张三 "));

        assertThat(result.addedCount()).isZero();
        assertThat(result.duplicateCount()).isEqualTo(2);
        assertThat(result.studentCount()).isEqualTo(2);
        assertThat(Files.readString(roster)).isEqualTo(before);
    }

    @Test
    void invalidBatchDoesNotPartiallyAddStudents() {
        String longName = "a".repeat(81);
        assertThatThrownBy(() -> students.addBatch(List.of("王五", longName)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).status())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(students.list()).containsExactly("张三", "李四");
    }

    @Test
    void lastStudentCannotBeRemoved() {
        students.remove("张三");
        assertThatThrownBy(() -> students.remove("李四"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).status())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(students.list()).containsExactly("李四");
    }
}
