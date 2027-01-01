package campus.melody.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminAuthServiceTest {

    @Test
    void directStartupRequiresExplicitCredentials() {
        assertThatThrownBy(new AdminAuthService(" ", "test-password", "", "")::checkConfiguration)
            .hasMessageContaining("CAMPUS_ADMIN_USERNAME");
        assertThatThrownBy(new AdminAuthService("test", "", "", "")::checkConfiguration)
            .hasMessageContaining("CAMPUS_ADMIN_PASSWORD");
        assertThatThrownBy(new AdminAuthService("test", "admin123", "", "")::checkConfiguration)
            .hasMessageContaining("local preview");
        assertThatThrownBy(new TeacherService(null, "")::checkConfiguration)
            .hasMessageContaining("CAMPUS_TEACHER_PASSWORD");
        assertThatThrownBy(new TeacherService(null, "local-teacher-password")::checkConfiguration)
            .hasMessageContaining("local preview");
    }

    @Test
    void noDeploymentPrivilegesAreGrantedByDefault() {
        DeploymentPrivileges privileges = new DeploymentPrivileges("", "", "");
        assertThat(privileges.isSuperAdmin("admin")).isFalse();
        assertThat(privileges.canPinForum("张三")).isFalse();
        assertThat(privileges.canMaintainAnyVolunteerTask("张三")).isFalse();
    }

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
