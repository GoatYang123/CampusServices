package campus.melody.repository;

import campus.melody.model.AppSettings;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class SettingsRepository {
    private final JdbcTemplate jdbc;

    public SettingsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public AppSettings get() {
        return jdbc.queryForObject("""
                SELECT site_name, site_description, announcement, rules,
                       registration_open, requests_open, votes_open, updated_at
                FROM app_settings WHERE id = 1
                """, (rs, rowNum) -> new AppSettings(
                rs.getString("site_name"),
                rs.getString("site_description"),
                rs.getString("announcement"),
                rs.getString("rules"),
                rs.getBoolean("registration_open"),
                rs.getBoolean("requests_open"),
                rs.getBoolean("votes_open"),
                rs.getTimestamp("updated_at").toInstant()));
    }

    public void update(String siteName, String siteDescription, String announcement, String rules,
                       boolean registrationOpen, boolean requestsOpen, boolean votesOpen) {
        jdbc.update("""
                UPDATE app_settings
                SET site_name = ?, site_description = ?, announcement = ?, rules = ?,
                    registration_open = ?, requests_open = ?, votes_open = ?, updated_at = ?
                WHERE id = 1
                """, siteName, siteDescription, announcement, rules, registrationOpen, requestsOpen, votesOpen,
                Timestamp.from(Instant.now()));
    }
}
