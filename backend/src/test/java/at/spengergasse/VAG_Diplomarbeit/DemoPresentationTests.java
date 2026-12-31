package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.service.DemoPresentation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.assertThat;

class DemoPresentationTests {
    @Test
    void presentationPolicyExposesConfiguredDemoAccountsOnlyInLocalOrDemoProfile() {
        for (String profile : new String[]{"local", "demo", "test", "prod", "local,production"}) {
            var environment = new MockEnvironment();
            environment.setActiveProfiles(profile.split(","));
            var service = new DemoPresentation(environment, true, "fixture-admin",
                    "fixture-employee", "fixture-customer");
            boolean active = profile.equals("local") || profile.equals("demo");
            assertThat(service.accessPolicy(false).registrationAllowed()).isEqualTo(!active);
            var accounts = service.accessPolicy(false).accounts();
            if (active) {
                assertThat(accounts).containsExactly(
                        new DemoPresentation.DemoAccount("Admin", "admin", "fixture-admin"),
                        new DemoPresentation.DemoAccount("Employee", "employee", "fixture-employee"),
                        new DemoPresentation.DemoAccount("Customer", "customer", "fixture-customer"));
            } else {
                assertThat(accounts).isEmpty();
            }
            assertThat(service.accessPolicy(true).registrationAllowed()).isTrue();
        }
    }

    @Test
    void disabledCheckoutDoesNotExposeDemoAccounts() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("local");
        var service = new DemoPresentation(environment, false, "fixture-admin",
                "fixture-employee", "fixture-customer");
        assertThat(service.accessPolicy(false).registrationAllowed()).isTrue();
        assertThat(service.accessPolicy(false).accounts()).isEmpty();
    }
}
