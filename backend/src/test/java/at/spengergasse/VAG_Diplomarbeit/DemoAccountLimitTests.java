package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.service.DemoPresentation;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class DemoAccountLimitTests {
    private final UserRepository repository = mock(UserRepository.class);
    private final JdbcTemplate database = mock(JdbcTemplate.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final UserService service = new UserService();

    @BeforeEach
    void configureDemo() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("local");
        ReflectionTestUtils.setField(service, "demoPresentation", new DemoPresentation(environment, true, "", ""));
        ReflectionTestUtils.setField(service, "userRepository", repository);
        ReflectionTestUtils.setField(service, "database", database);
        ReflectionTestUtils.setField(service, "passwordEncoder", encoder);
    }

    @Test
    void allTenAccountsIncludingPendingAccountsExhaustTheGlobalLimit() {
        when(repository.count()).thenReturn(10L);
        assertThat(service.hasAccountCapacity()).isFalse();
        assertThatThrownBy(() -> service.add("fixture-customer", "fixture-password", "fixture@example.test", Set.of(Role.CUSTOMER)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        assertThatThrownBy(() -> service.add("fixture-employee", "employee@example.test", Set.of(Role.EMPLOYEE)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        assertThatThrownBy(() -> service.add(new User()))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        verify(database, times(3)).execute("LOCK TABLE registered_user IN SHARE ROW EXCLUSIVE MODE");
        verify(repository, never()).save(any(User.class));
    }

    @Test
    void tenthAccountIsSavedAfterAcquiringLockAndCountingExistingAccounts() {
        when(repository.count()).thenReturn(9L);
        when(encoder.encode(anyString())).thenReturn("fixture-hash");
        when(repository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        var account = service.add("fixture-customer", "fixture-password", "fixture@example.test", Set.of(Role.CUSTOMER));
        assertThat(account.getUsername()).isEqualTo("fixture-customer");
        var order = inOrder(database, repository);
        order.verify(database).execute("LOCK TABLE registered_user IN SHARE ROW EXCLUSIVE MODE");
        order.verify(repository).count();
        order.verify(repository).save(any(User.class));
    }
}
