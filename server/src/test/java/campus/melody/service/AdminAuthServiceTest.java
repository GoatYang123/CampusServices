package campus.melody.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAuthServiceTest {

    @Test
    void acceptsOnlyConfiguredNamesWithoutPasswords() {
        AdminAuthService service = new AdminAuthService("primary, Secondary Name");

        assertThat(service.authenticate("primary")).isTrue();
        assertThat(service.authenticate(" Primary ")).isTrue();
        assertThat(service.authenticate("secondary name")).isTrue();
        assertThat(service.authenticate("unknown")).isFalse();
        assertThat(service.authenticate("")).isFalse();
        assertThat(service.authenticate(null)).isFalse();

        AdminAuthService primaryOnly = new AdminAuthService("primary");
        assertThat(primaryOnly.authenticate("Secondary Name")).isFalse();
    }
}
