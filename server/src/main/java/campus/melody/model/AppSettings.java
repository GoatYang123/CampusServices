package campus.melody.model;

import java.time.Instant;

public record AppSettings(String siteName, String siteDescription, String announcement, String rules,
        boolean registrationOpen, boolean requestsOpen, boolean votesOpen, boolean forumOpen,
        boolean melodyOpen, boolean volunteerOpen, boolean cafeteriaOpen, boolean gpaOpen,
        Double volunteerGraduationHours, String forumTitle, String forumSubtitle,
        String melodyTitle, String melodySubtitle, String volunteerTitle, String volunteerSubtitle,
        String gpaTitle, String gpaSubtitle, String siteSkin, boolean songReviewRequired,
        int semesterRequestLimit, Instant updatedAt) {
}
