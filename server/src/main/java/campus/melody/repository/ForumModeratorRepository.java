/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Repository
 */
package campus.melody.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ForumModeratorRepository {
    private final JdbcTemplate jdbc;

    public ForumModeratorRepository(JdbcTemplate jdbcTemplate) {
        this.jdbc = jdbcTemplate;
    }

    public boolean isModerator(String string) {
        return this.hasPermission("forum_moderators", string);
    }

    public boolean isVideoUploader(String string) {
        return this.hasPermission("video_upload_permissions", string);
    }

    public boolean isSongModerator(String string) {
        return this.hasPermission("song_moderators", string);
    }

    private boolean hasPermission(String string, String string2) {
        if (!string.equals("forum_moderators") && !string.equals("video_upload_permissions") && !string.equals("song_moderators")) {
            throw new IllegalArgumentException();
        }
        Integer n = (Integer)this.jdbc.queryForObject("SELECT COUNT(*) FROM " + string + " WHERE student_hash = ?", Integer.class, new Object[]{string2});
        return n != null && n > 0;
    }

    public Set<String> findAllHashes() {
        return new HashSet<String>(this.jdbc.queryForList("SELECT student_hash FROM forum_moderators", String.class));
    }

    public Set<String> findAllVideoUploaderHashes() {
        return new HashSet<String>(this.jdbc.queryForList("SELECT student_hash FROM video_upload_permissions", String.class));
    }

    public Set<String> findAllSongModeratorHashes() {
        return new HashSet<String>(this.jdbc.queryForList("SELECT student_hash FROM song_moderators", String.class));
    }

    public void grant(String string, String string2, String string3) {
        this.jdbc.update("MERGE INTO forum_moderators (student_hash, student_name, granted_by, created_at) KEY(student_hash) VALUES (?, ?, ?, ?)", new Object[]{string, string2, string3, Timestamp.from(Instant.now())});
    }

    public void grantVideoUploader(String string, String string2, String string3) {
        this.jdbc.update("MERGE INTO video_upload_permissions (student_hash, student_name, granted_by, created_at) KEY(student_hash) VALUES (?, ?, ?, ?)", new Object[]{string, string2, string3, Timestamp.from(Instant.now())});
    }

    public void grantSongModerator(String string, String string2, String string3) {
        this.jdbc.update("MERGE INTO song_moderators (student_hash, student_name, granted_by, created_at) KEY(student_hash) VALUES (?, ?, ?, ?)", new Object[]{string, string2, string3, Timestamp.from(Instant.now())});
    }

    public void revoke(String string) {
        this.jdbc.update("DELETE FROM forum_moderators WHERE student_hash = ?", new Object[]{string});
    }

    public void revokeVideoUploader(String string) {
        this.jdbc.update("DELETE FROM video_upload_permissions WHERE student_hash = ?", new Object[]{string});
    }

    public void revokeSongModerator(String string) {
        this.jdbc.update("DELETE FROM song_moderators WHERE student_hash = ?", new Object[]{string});
    }
}
