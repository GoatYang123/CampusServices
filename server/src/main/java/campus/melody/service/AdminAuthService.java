package campus.melody.service;

import jakarta.annotation.PostConstruct;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {
    private final Set<String> adminNames;

    public AdminAuthService(@Value("${campus.admin-names:}") String configuredNames) {
        this.adminNames = Arrays.stream((configuredNames == null ? "" : configuredNames).split(","))
            .map(NameNormalizer::normalize)
            .filter(name -> !name.isBlank())
            .collect(Collectors.toUnmodifiableSet());
    }

    @PostConstruct
    void checkConfiguration() {
        if (this.adminNames.isEmpty()) {
            throw new IllegalStateException("CAMPUS_ADMIN_NAMES must be configured before startup");
        }
    }

    public boolean authenticate(String candidateUsername) {
        return candidateUsername != null && this.adminNames.contains(NameNormalizer.normalize(candidateUsername));
    }
}
