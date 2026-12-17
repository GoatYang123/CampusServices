package campus.melody.model;

import java.time.Instant;

public record OperationLog(long id, String actor, String action, String target, Instant createdAt) {
}
