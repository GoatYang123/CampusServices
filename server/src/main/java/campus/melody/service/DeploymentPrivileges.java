package campus.melody.service;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DeploymentPrivileges {
    private final String superAdminUsername;
    private final Set<String> forumPinOperators;
    private final Set<String> volunteerMaintainers;

    public DeploymentPrivileges(
        @Value("${campus.super-admin-username:}") String superAdminUsername,
        @Value("${campus.forum-pin-operators:}") String forumPinOperators,
        @Value("${campus.volunteer-maintainers:}") String volunteerMaintainers) {
        this.superAdminUsername = superAdminUsername == null ? "" : superAdminUsername.strip();
        this.forumPinOperators = parseNames(forumPinOperators);
        this.volunteerMaintainers = parseNames(volunteerMaintainers);
    }

    public boolean isSuperAdmin(String candidate) {
        return !this.superAdminUsername.isBlank() && candidate != null
            && this.superAdminUsername.equalsIgnoreCase(candidate.strip());
    }

    public boolean canPinForum(String candidate) {
        return containsNormalized(this.forumPinOperators, candidate);
    }

    public boolean canMaintainAnyVolunteerTask(String candidate) {
        return containsNormalized(this.volunteerMaintainers, candidate);
    }

    private static Set<String> parseNames(String value) {
        if (value == null || value.isBlank()) return Set.of();
        return Arrays.stream(value.split(","))
            .map(NameNormalizer::normalize)
            .filter(name -> !name.isBlank())
            .collect(Collectors.toUnmodifiableSet());
    }

    private static boolean containsNormalized(Set<String> names, String candidate) {
        return candidate != null && names.contains(NameNormalizer.normalize(candidate));
    }
}
