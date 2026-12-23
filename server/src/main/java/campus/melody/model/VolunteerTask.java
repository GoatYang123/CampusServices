package campus.melody.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record VolunteerTask(long id, String title, String description, LocalDate serviceDate,
    BigDecimal durationHours, String reward, String authorName, String authorHash, int capacity, int confirmedCount, String myStatus, Instant createdAt) {
}
