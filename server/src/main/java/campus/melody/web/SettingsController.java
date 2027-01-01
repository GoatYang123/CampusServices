/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.model.AppSettings;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.service.StudentService;
import campus.melody.service.TurnstileService;
import campus.melody.web.ApiResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value={"/api/settings"})
public class SettingsController {
    public static final String SITE_VERSION = "1.3.8";
    private final SettingsRepository settings;
    private final SongRepository songs;
    private final StudentService students;
    private final TurnstileService turnstile;

    public SettingsController(SettingsRepository settingsRepository, SongRepository songRepository, StudentService studentService, TurnstileService turnstileService) {
        this.settings = settingsRepository;
        this.songs = songRepository;
        this.students = studentService;
        this.turnstile = turnstileService;
    }

    @GetMapping(value={"/public"})
    public Map<String, Object> publicSettings() {
        AppSettings appSettings = this.settings.get();
        LinkedHashMap<String, Object> linkedHashMap = new LinkedHashMap<String, Object>();
        linkedHashMap.put("siteName", appSettings.siteName());
        linkedHashMap.put("siteDescription", appSettings.siteDescription());
        linkedHashMap.put("siteVersion", SITE_VERSION);
        linkedHashMap.put("turnstileEnabled", this.turnstile.isEnabled());
        linkedHashMap.put("turnstileSiteKey", this.turnstile.isEnabled() ? this.turnstile.getSiteKey() : "");
        linkedHashMap.put("announcement", appSettings.announcement());
        linkedHashMap.put("rules", appSettings.rules());
        linkedHashMap.put("registrationOpen", appSettings.registrationOpen());
        linkedHashMap.put("requestsOpen", appSettings.requestsOpen());
        linkedHashMap.put("votesOpen", appSettings.votesOpen());
        linkedHashMap.put("forumOpen", appSettings.forumOpen());
        linkedHashMap.put("melodyOpen", appSettings.melodyOpen());
        linkedHashMap.put("volunteerOpen", appSettings.volunteerOpen());
        linkedHashMap.put("cafeteriaOpen", appSettings.cafeteriaOpen());
        linkedHashMap.put("gpaOpen", appSettings.gpaOpen());
        linkedHashMap.put("songReviewRequired", appSettings.songReviewRequired());
        linkedHashMap.put("semesterRequestLimit", appSettings.semesterRequestLimit());
        linkedHashMap.put("semesterKey", campus.melody.service.SongSemester.current().key());
        linkedHashMap.put("semesterLabel", campus.melody.service.SongSemester.current().label());
        linkedHashMap.put("volunteerGraduationHours", appSettings.volunteerGraduationHours());
        linkedHashMap.put("forumTitle", appSettings.forumTitle());
        linkedHashMap.put("forumSubtitle", appSettings.forumSubtitle());
        linkedHashMap.put("melodyTitle", appSettings.melodyTitle());
        linkedHashMap.put("melodySubtitle", appSettings.melodySubtitle());
        linkedHashMap.put("volunteerTitle", appSettings.volunteerTitle());
        linkedHashMap.put("volunteerSubtitle", appSettings.volunteerSubtitle());
        linkedHashMap.put("gpaTitle", appSettings.gpaTitle());
        linkedHashMap.put("gpaSubtitle", appSettings.gpaSubtitle());
        linkedHashMap.put("siteSkin", appSettings.siteSkin());
        linkedHashMap.put("pendingCount", this.songs.countApproved(false));
        linkedHashMap.put("playedCount", this.songs.countApproved(true));
        linkedHashMap.put("studentCount", this.students.count());
        return ApiResponse.ok(linkedHashMap);
    }
}
