/*
 * Decompiled with CFR 0.152.
 */
package campus.melody.model;

import java.time.Instant;

public record AppSettings(String siteName, String siteDescription, String announcement, String rules, boolean registrationOpen, boolean requestsOpen, boolean votesOpen, boolean forumOpen, Double volunteerGraduationHours,
    String forumTitle, String forumSubtitle, String melodyTitle, String melodySubtitle,
    String volunteerTitle, String volunteerSubtitle, String gpaTitle, String gpaSubtitle, String siteSkin, Instant updatedAt) {
}
