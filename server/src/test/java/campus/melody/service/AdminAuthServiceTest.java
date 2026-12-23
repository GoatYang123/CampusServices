package campus.melody.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAuthServiceTest {

    @Test
    void acceptsEitherConfiguredAdminWithoutAcceptingInvalidCredentials() {
        AdminAuthService service = new AdminAuthService(
            "primary", "primary-password", "secondary", "secondary-password");

        assertThat(service.authenticate("primary", "primary-password")).isTrue();
        assertThat(service.authenticate("secondary", "secondary-password")).isTrue();
        assertThat(service.authenticate("secondary", "primary-password")).isFalse();
        assertThat(service.authenticate("unknown", "secondary-password")).isFalse();
        assertThat(service.authenticate(null, null)).isFalse();

        AdminAuthService primaryOnly = new AdminAuthService("primary", "primary-password", "", "");
        assertThat(primaryOnly.authenticate("", "")).isFalse();
    }
}
