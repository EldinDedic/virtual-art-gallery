package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.service.OrderQrService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OrderQrServiceTests {
    @Test
    void simulationFailsClosedOutsideDemoAndWithMixedProductionProfiles() {
        for (String profiles : new String[]{"prod", "production", "local,prod", "demo,production", "staging", ""}) {
            var environment = new MockEnvironment();
            if (!profiles.isEmpty()) environment.setActiveProfiles(profiles.split(","));
            var service = new OrderQrService("", true, environment, Clock.systemUTC());
            assertThat(service.simulationAllowed()).isFalse();
            assertThatThrownBy(() -> service.verifyScan("expected", null, "employee", 1))
                    .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        }
        var local = new MockEnvironment();
        local.setActiveProfiles("local");
        assertThat(new OrderQrService("", false, local, Clock.systemUTC()).simulationAllowed()).isFalse();
        assertThat(new OrderQrService("", true, local, Clock.systemUTC()).simulationAllowed()).isTrue();
    }

    @Test
    void proofExpiresAndCannotBeTransferredToAnotherPosition() {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        var service = new OrderQrService("", false, new MockEnvironment(), clock);
        var proof = service.verifyScan("fixture", "fixture", "employee", 1);
        service.requireProof("fixture", "employee", 1, proof);
        assertThatThrownBy(() -> service.requireProof("fixture", "employee", 2, proof))
                .isInstanceOf(ResponseStatusException.class);
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(600));
        assertThatThrownBy(() -> service.requireProof("fixture", "employee", 1, proof))
                .isInstanceOf(ResponseStatusException.class);
    }
}
