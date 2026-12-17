package campus.melody.model;

import java.time.Instant;

public record AppSettings(
        String siteName,
        String siteDescription,
        String announcement,
        String rules,
        boolean registrationOpen,
        boolean requestsOpen,
        boolean votesOpen,
        Instant updatedAt
) {
}
