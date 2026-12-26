/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Repository
 */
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
        return (AppSettings)this.jdbc.queryForObject("SELECT site_name, site_description, announcement, rules,\n       registration_open, requests_open, votes_open, forum_open, volunteer_graduation_hours,\n       forum_title, forum_subtitle, melody_title, melody_subtitle,\n       volunteer_title, volunteer_subtitle, gpa_title, gpa_subtitle, site_skin, updated_at\nFROM app_settings WHERE id = 1\n", (rs, rowNum) -> new AppSettings(rs.getString("site_name"), rs.getString("site_description"), rs.getString("announcement"), rs.getString("rules"), rs.getBoolean("registration_open"), rs.getBoolean("requests_open"), rs.getBoolean("votes_open"), rs.getBoolean("forum_open"), rs.getDouble("volunteer_graduation_hours"),
            rs.getString("forum_title"), rs.getString("forum_subtitle"), rs.getString("melody_title"), rs.getString("melody_subtitle"),
            rs.getString("volunteer_title"), rs.getString("volunteer_subtitle"), rs.getString("gpa_title"), rs.getString("gpa_subtitle"), rs.getString("site_skin"), rs.getTimestamp("updated_at").toInstant()));
    }

    public void update(String siteName, String siteDescription, String announcement, String rules, boolean registrationOpen, boolean requestsOpen, boolean votesOpen, boolean forumOpen, double volunteerGraduationHours,
        String forumTitle, String forumSubtitle, String melodyTitle, String melodySubtitle,
        String volunteerTitle, String volunteerSubtitle, String gpaTitle, String gpaSubtitle, String siteSkin) {
        this.jdbc.update("UPDATE app_settings\nSET site_name = ?, site_description = ?, announcement = ?, rules = ?,\n    registration_open = ?, requests_open = ?, votes_open = ?, forum_open = ?, volunteer_graduation_hours = ?,\n    forum_title = ?, forum_subtitle = ?, melody_title = ?, melody_subtitle = ?,\n    volunteer_title = ?, volunteer_subtitle = ?, gpa_title = ?, gpa_subtitle = ?, site_skin = ?, updated_at = ?\nWHERE id = 1\n",
            siteName, siteDescription, announcement, rules, registrationOpen, requestsOpen, votesOpen, forumOpen, volunteerGraduationHours,
            forumTitle, forumSubtitle, melodyTitle, melodySubtitle, volunteerTitle, volunteerSubtitle, gpaTitle, gpaSubtitle, siteSkin, Timestamp.from(Instant.now()));
    }
}
