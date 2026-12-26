package campus.melody.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SongSemesterTest {
    @Test
    void springSemesterCoversFebruaryThroughAugust() {
        SongSemester semester = SongSemester.at(Instant.parse("2026-08-31T15:59:59Z"));
        assertThat(semester.key()).isEqualTo("2026-SPRING");
        assertThat(semester.label()).isEqualTo("2026 春季学期");
        assertThat(semester.startInclusive()).isEqualTo(Instant.parse("2026-01-31T16:00:00Z"));
        assertThat(semester.endExclusive()).isEqualTo(Instant.parse("2026-08-31T16:00:00Z"));
    }

    @Test
    void autumnSemesterStartsInSeptember() {
        SongSemester semester = SongSemester.at(Instant.parse("2026-09-01T00:00:00Z"));
        assertThat(semester.key()).isEqualTo("2026-AUTUMN");
        assertThat(semester.startInclusive()).isEqualTo(Instant.parse("2026-08-31T16:00:00Z"));
        assertThat(semester.endExclusive()).isEqualTo(Instant.parse("2027-01-31T16:00:00Z"));
    }

    @Test
    void januaryBelongsToPreviousAutumnSemester() {
        SongSemester semester = SongSemester.at(Instant.parse("2027-01-01T00:00:00Z"));
        assertThat(semester.key()).isEqualTo("2026-AUTUMN");
        assertThat(semester.label()).isEqualTo("2026 秋季学期");
    }
}
