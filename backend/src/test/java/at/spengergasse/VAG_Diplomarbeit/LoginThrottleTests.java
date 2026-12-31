package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.security.LoginClientAddress;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.LoginAttemptLimiter;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "vag.demo-data=false")
@AutoConfigureMockMvc
@Transactional
class LoginThrottleTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private ObjectMapper json;
    @MockitoBean private Clock clock;
    private final String username = "login-" + UUID.randomUUID();
    private final String password = UUID.randomUUID().toString();
    private long now;

    @BeforeEach
    void setTime() {
        now = Instant.parse("2026-01-01T10:00:00Z").toEpochMilli();
        advance(0);
    }

    @Test
    void repeatedFailuresAcrossAddressesDelayEvenCorrectCredentialsUntilExpiry() throws Exception {
        users.add(username, password, username + "@example.test", Set.of(Role.ADMIN));
        for (int i = 0; i < 5; i++) {
            login("192.0.2." + i, username, "wrong-fixture").andExpect(status().isUnauthorized());
        }
        login("192.0.2.10", username, password).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "2"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().string(""));
        advance(1500);
        login("192.0.2.11", username, password).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"));
        advance(500);
        login("192.0.2.12", username, password).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.roles[0].authority").value("ROLE_ADMIN"));
        login("192.0.2.12", username, "wrong-fixture").andExpect(status().isUnauthorized());
        login("192.0.2.12", username, password).andExpect(status().isOk());
    }

    @Test
    void oneAddressCannotBypassTheWindowByChangingNamesOrForwardedHeaders() throws Exception {
        for (int i = 0; i < 30; i++) {
            login("198.51.100.10", username + i, "short").andExpect(status().isUnauthorized());
        }
        login("198.51.100.10", username, "short").andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"));
        login("198.51.100.11", username, "short").andExpect(status().isUnauthorized());
        advance(60_000);
        login("198.51.100.10", username, "short").andExpect(status().isUnauthorized());
    }

    @Test
    void unknownUsernameTriggersTheSameDelayWithIncreasingBackoff() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("203.0.113.1", username, password).andExpect(status().isUnauthorized());
        }
        login("203.0.113.2", username, password).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "2"));
        advance(2000);
        login("203.0.113.2", username, password).andExpect(status().isUnauthorized());
        login("203.0.113.3", username, password).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "4"));
        advance(15 * 60_000);
        login("203.0.113.3", username, password).andExpect(status().isUnauthorized());
        login("203.0.113.3", username, password).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyTrustedProxyCanSupplyTheLastClientAddress() {
        var resolver = new LoginClientAddress("192.0.2.1");
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.1");
        request.addHeader("X-Forwarded-For", "203.0.113.99, 198.51.100.2");
        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.2");
        request.setRemoteAddr("192.0.2.2");
        assertThat(resolver.resolve(request)).isEqualTo("192.0.2.2");
    }

    @Test
    void concurrentRequestsCannotReserveMultipleAttemptsForOneAccount() throws Exception {
        var limiter = new LoginAttemptLimiter(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
        var start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var requests = new ArrayList<Future<Long>>();
            for (int i = 0; i < 12; i++) {
                String address = "192.0.2." + i;
                requests.add(pool.submit(() -> {
                    start.await();
                    return limiter.begin(address, username);
                }));
            }
            start.countDown();
            var results = new ArrayList<Long>();
            for (var request : requests) results.add(request.get());
            assertThat(results).containsOnly(0L, 1L).containsOnlyOnce(0L);
        }
        limiter.finish(username, true);
        assertThat(limiter.begin("192.0.2.20", username)).isZero();
    }

    private void advance(long milliseconds) {
        now += milliseconds;
        doReturn(now).when(clock).millis();
        doReturn(Instant.ofEpochMilli(now)).when(clock).instant();
        doReturn(ZoneOffset.UTC).when(clock).getZone();
    }

    private ResultActions login(String address, String name, String secret) throws Exception {
        return mvc.perform(post("/api/public/login")
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .header("X-Forwarded-For", "203.0.113." + (name.hashCode() & 255))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", secret))));
    }
}
