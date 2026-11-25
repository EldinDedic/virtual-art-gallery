package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.JwtService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.PasswordResetService.ResetMail;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class AuthenticationFlowTests {
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper json;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwords;
    @Autowired private ApplicationEvents events;
    @Autowired private JdbcTemplate sql;

    private User user;
    private String originalPassword;
    private String bearer;

    @BeforeEach
    void setup() {
        originalPassword = UUID.randomUUID().toString();
        user = new User();
        user.setUsername("auth-test");
        user.setEmail("auth-test@example.test");
        user.setRoles(Set.of(Role.CUSTOMER));
        user.setUnlocked(true);
        user.setPassword(passwords.encode(originalPassword));
        users.saveAndFlush(user);
        bearer = "Bearer " + jwt.generateToken(user.getUsername());
        users.flush();
    }

    @Test
    void logoutRevokesTheSameTokenOnTheServer() throws Exception {
        mvc.perform(get("/api/me").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(post("/api/logout").header("Authorization", bearer)).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    @Test
    void idleSessionCanNoLongerAuthenticate() throws Exception {
        int touched = sql.update("update login_session set last_seen_at = ? where user_id = ?",
                OffsetDateTime.now().minusMinutes(31), user.getId());
        assertThat(touched).isEqualTo(1);
        mvc.perform(get("/api/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    @Test
    void resetIsOneTimeAndRevokesExistingSessions() throws Exception {
        mvc.perform(post("/api/public/password-help").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "obsolete@example.test"))))
                .andExpect(status().isOk());
        assertThat(events.stream(ResetMail.class)).isEmpty();

        var resetRequest = json.writeValueAsString(Map.of("email", user.getEmail()));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/public/password-help").contentType(MediaType.APPLICATION_JSON).content(resetRequest))
                    .andExpect(status().isOk());
        }
        var generated = events.stream(ResetMail.class).toList();
        assertThat(generated).hasSize(1);

        var link = generated.getFirst().link();
        var newPassword = UUID.randomUUID().toString();
        var body = json.writeValueAsString(Map.of("token", link.substring(link.lastIndexOf('/') + 1),
                "password", newPassword));
        mvc.perform(post("/api/public/password-reset").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());

        assertThat(passwords.matches(newPassword, user.getPassword())).isTrue();
        assertThat(passwords.matches(originalPassword, user.getPassword())).isFalse();
        mvc.perform(post("/api/public/password-reset").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }
}
