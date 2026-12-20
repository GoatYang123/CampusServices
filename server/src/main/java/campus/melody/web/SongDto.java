/*
 * Decompiled with CFR 0.152.
 */
package campus.melody.web;

import campus.melody.model.SongWithVotes;
import java.time.Instant;

public record SongDto(long id, String requesterName, String studentHash, String songName, String artist, String message, long votes, boolean votedByMe, boolean played, String reviewStatus, Instant createdAt, Instant playedAt, Instant reviewedAt, String reviewedBy, Long neteaseSongId, String coverUrl, Long durationMs) {
    public static SongDto publicView(SongWithVotes songWithVotes) {
        return new SongDto(songWithVotes.id(), SongDto.maskName(songWithVotes.requesterName()), null, songWithVotes.songName(), songWithVotes.artist(), songWithVotes.message(), songWithVotes.votes(), songWithVotes.votedByMe(), songWithVotes.played(), songWithVotes.reviewStatus(), songWithVotes.createdAt(), songWithVotes.playedAt(), songWithVotes.reviewedAt(), null, songWithVotes.neteaseSongId(), songWithVotes.coverUrl(), songWithVotes.durationMs());
    }

    public static SongDto adminView(SongWithVotes songWithVotes) {
        String string = songWithVotes.studentHash();
        return new SongDto(songWithVotes.id(), songWithVotes.requesterName(), string.substring(0, 12) + "\u2026", songWithVotes.songName(), songWithVotes.artist(), songWithVotes.message(), songWithVotes.votes(), songWithVotes.votedByMe(), songWithVotes.played(), songWithVotes.reviewStatus(), songWithVotes.createdAt(), songWithVotes.playedAt(), songWithVotes.reviewedAt(), songWithVotes.reviewedBy(), songWithVotes.neteaseSongId(), songWithVotes.coverUrl(), songWithVotes.durationMs());
    }

    private static String maskName(String string) {
        int n = string.codePointCount(0, string.length());
        if (n <= 1) {
            return "*";
        }
        String string2 = string.substring(0, string.offsetByCodePoints(0, 1));
        return string2 + "*".repeat(Math.min(2, n - 1));
    }
}
