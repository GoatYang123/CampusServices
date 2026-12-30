package campus.melody.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record CafeteriaMenu(
        Long id,
        LocalDate menuDate,
        String sourceImageUrl,
        String rawText,
        Instant updatedAt,
        List<Dish> dishes) {

    public record Dish(
            long id,
            String name,
            String meal,
            long photoCount,
            String coverUrl,
            List<Photo> photos,
            List<Comment> comments) {}

    public record Photo(
            long id,
            String authorName,
            String imageUrl,
            Instant createdAt) {}

    public record Comment(
            long id,
            String authorName,
            String content,
            Instant createdAt) {}
}
