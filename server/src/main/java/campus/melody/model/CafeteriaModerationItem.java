package campus.melody.model;

import java.time.Instant;
import java.time.LocalDate;

public record CafeteriaModerationItem(
        String kind,
        long id,
        long dishId,
        String dishName,
        LocalDate menuDate,
        String authorName,
        String content,
        String imageUrl,
        String moderationReason,
        Instant createdAt) {}
