package campus.melody.model;

import java.time.Instant;

public record VolunteerParticipation(long id, long taskId, String studentHash, String studentName,
    String status, int position, Instant createdAt) {
}
