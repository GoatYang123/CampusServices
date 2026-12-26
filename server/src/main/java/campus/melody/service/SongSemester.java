package campus.melody.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** 春季学期为 2 月至 8 月，秋季学期为 9 月至次年 1 月。 */
public record SongSemester(String key, String label, Instant startInclusive, Instant endExclusive) {
    private static final ZoneId SCHOOL_ZONE = ZoneId.of("Asia/Shanghai");

    public static SongSemester current() {
        return at(Instant.now());
    }

    public static SongSemester at(Instant instant) {
        LocalDate date = instant.atZone(SCHOOL_ZONE).toLocalDate();
        boolean autumn = date.getMonthValue() >= 9 || date.getMonthValue() == 1;
        int startYear = date.getMonthValue() == 1 ? date.getYear() - 1 : date.getYear();
        LocalDate start = autumn ? LocalDate.of(startYear, 9, 1) : LocalDate.of(startYear, 2, 1);
        LocalDate end = autumn ? LocalDate.of(startYear + 1, 2, 1) : LocalDate.of(startYear, 9, 1);
        String season = autumn ? "AUTUMN" : "SPRING";
        String label = startYear + (autumn ? " 秋季学期" : " 春季学期");
        return new SongSemester(startYear + "-" + season, label,
                start.atStartOfDay(SCHOOL_ZONE).toInstant(), end.atStartOfDay(SCHOOL_ZONE).toInstant());
    }
}
