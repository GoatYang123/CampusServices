package campus.melody.model;

import java.time.Instant;

public record SongWithVotes(
        long id,
        String studentHash,
        String requesterName,
        String songName,
        String artist,
        String message,
        long votes,
        boolean votedByMe,
        boolean played,
        String reviewStatus,
        Instant createdAt,
        Instant playedAt,
        Instant reviewedAt,
        String reviewedBy
) {
}
