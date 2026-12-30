package campus.melody.repository;

import campus.melody.model.AppSettings;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SettingsRepository {
    private final JdbcTemplate jdbc;

    public SettingsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public AppSettings get() {
        return jdbc.queryForObject("""
                SELECT site_name, site_description, announcement, rules,
                       registration_open, requests_open, votes_open, forum_open,
                       melody_open, volunteer_open, cafeteria_open, gpa_open, volunteer_graduation_hours,
                       forum_title, forum_subtitle, melody_title, melody_subtitle,
                       volunteer_title, volunteer_subtitle, gpa_title, gpa_subtitle, site_skin,
                       song_review_required, semester_request_limit, updated_at
                FROM app_settings WHERE id = 1
                """, (rs, rowNum) -> new AppSettings(
                rs.getString("site_name"), rs.getString("site_description"),
                rs.getString("announcement"), rs.getString("rules"),
                rs.getBoolean("registration_open"), rs.getBoolean("requests_open"),
                rs.getBoolean("votes_open"), rs.getBoolean("forum_open"),
                rs.getBoolean("melody_open"), rs.getBoolean("volunteer_open"),
                rs.getBoolean("cafeteria_open"), rs.getBoolean("gpa_open"),
                rs.getDouble("volunteer_graduation_hours"),
                rs.getString("forum_title"), rs.getString("forum_subtitle"),
                rs.getString("melody_title"), rs.getString("melody_subtitle"),
                rs.getString("volunteer_title"), rs.getString("volunteer_subtitle"),
                rs.getString("gpa_title"), rs.getString("gpa_subtitle"), rs.getString("site_skin"),
                rs.getBoolean("song_review_required"), rs.getInt("semester_request_limit"),
                rs.getTimestamp("updated_at").toInstant()));
    }

    public void update(String siteName, String siteDescription, String announcement, String rules,
            boolean registrationOpen, boolean requestsOpen, boolean votesOpen, boolean forumOpen,
            boolean melodyOpen, boolean volunteerOpen, boolean cafeteriaOpen, boolean gpaOpen,
            double volunteerGraduationHours, String forumTitle, String forumSubtitle,
            String melodyTitle, String melodySubtitle, String volunteerTitle, String volunteerSubtitle,
            String gpaTitle, String gpaSubtitle, String siteSkin,
            boolean songReviewRequired, int semesterRequestLimit) {
        jdbc.update("""
                UPDATE app_settings
                SET site_name = ?, site_description = ?, announcement = ?, rules = ?,
                    registration_open = ?, requests_open = ?, votes_open = ?, forum_open = ?,
                    melody_open = ?, volunteer_open = ?, cafeteria_open = ?, gpa_open = ?,
                    volunteer_graduation_hours = ?, forum_title = ?, forum_subtitle = ?,
                    melody_title = ?, melody_subtitle = ?, volunteer_title = ?, volunteer_subtitle = ?,
                    gpa_title = ?, gpa_subtitle = ?, site_skin = ?,
                    song_review_required = ?, semester_request_limit = ?, updated_at = ?
                WHERE id = 1
                """, siteName, siteDescription, announcement, rules,
                registrationOpen, requestsOpen, votesOpen, forumOpen,
                melodyOpen, volunteerOpen, cafeteriaOpen, gpaOpen, volunteerGraduationHours,
                forumTitle, forumSubtitle, melodyTitle, melodySubtitle, volunteerTitle, volunteerSubtitle,
                gpaTitle, gpaSubtitle, siteSkin, songReviewRequired, semesterRequestLimit,
                Timestamp.from(Instant.now()));
    }

    public void updateSongPolicy(boolean reviewRequired, int semesterRequestLimit) {
        jdbc.update("""
                UPDATE app_settings
                SET song_review_required = ?, semester_request_limit = ?, updated_at = ?
                WHERE id = 1
                """, reviewRequired, semesterRequestLimit, Timestamp.from(Instant.now()));
    }
}
