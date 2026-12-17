package campus.melody.web;

import campus.melody.model.SongWithVotes;

import java.time.Instant;

public record SongDto(
        long id,
        String requesterName,
        String studentHash,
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
    public static SongDto publicView(SongWithVotes song) {
        return new SongDto(song.id(), maskName(song.requesterName()), null,
                song.songName(), song.artist(), song.message(), song.votes(),
                song.votedByMe(), song.played(), song.reviewStatus(), song.createdAt(),
                song.playedAt(), song.reviewedAt(), null);
    }

    public static SongDto adminView(SongWithVotes song) {
        String hash = song.studentHash();
        return new SongDto(song.id(), song.requesterName(), hash.substring(0, 12) + "…",
                song.songName(), song.artist(), song.message(), song.votes(),
                song.votedByMe(), song.played(), song.reviewStatus(), song.createdAt(),
                song.playedAt(), song.reviewedAt(), song.reviewedBy());
    }

    private static String maskName(String name) {
        int length = name.codePointCount(0, name.length());
        if (length <= 1) {
            return "*";
        }
        String first = name.substring(0, name.offsetByCodePoints(0, 1));
        return first + "*".repeat(Math.min(2, length - 1));
    }
}
