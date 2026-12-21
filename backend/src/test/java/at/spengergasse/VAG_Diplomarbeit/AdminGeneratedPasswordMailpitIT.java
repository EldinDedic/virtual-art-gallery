package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.UserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfSystemProperty(named = "vag.test.mailpit", matches = "true")
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "vag.demo-data=false",
        "spring.mail.host=127.0.0.1",
        "spring.mail.port=21025",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class AdminGeneratedPasswordMailpitIT {

    private static final URI MAILPIT = URI.create("http://127.0.0.1:26026");
    private static final Pattern GENERATED_PASSWORD_LINE = Pattern.compile("(?m)^[A-Za-z0-9_-]{43}$");

    @Autowired MockMvc mvc;
    @Autowired UserService users;
    @Autowired ObjectMapper json;

    @Test
    void adminCanSignInWithTheNewPasswordDeliveredByLocalMailpit() throws Exception {
        String username = "mailpit-generated-credential-" + UUID.randomUUID();
        String email = username + "@example.test";
        String previousPassword = UUID.randomUUID().toString();
        var account = users.add(username, previousPassword, email, Set.of(Role.ADMIN));
        var login = mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, previousPassword)))
                .andExpect(status().isOk()).andReturn();
        String previousToken = json.readTree(login.getResponse().getContentAsString()).get("token").asText();

        mvc.perform(post("/api/admin/accounts/" + account.getId() + "/generated-password")
                        .header("Authorization", "Bearer " + previousToken))
                .andExpect(status().isNoContent()).andExpect(content().string(""));

        try (HttpClient http = HttpClient.newHttpClient()) {
            String messageId = findMessage(http, email, "Neues VAG-Kennwort");
            JsonNode message = mailpitJson(http, "/api/v1/message/" + messageId);
            var passwordLine = GENERATED_PASSWORD_LINE.matcher(message.path("Text").asText());
            assertTrue(passwordLine.find(), "Die lokale Testnachricht enthält kein Kennwort.");
            mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody(username, passwordLine.group())))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
        }
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + previousToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void employeeCanActivateFromLocalInvitation() throws Exception {
        String name = "mailpit-team-" + UUID.randomUUID();
        String email = name + "@example.test";
        String password = UUID.randomUUID().toString();
        mvc.perform(post("/api/admin/accounts?role=EMPLOYEE")
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("fixture").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                        "username", name, "email", email, "firstname", "Test", "lastname", "Team"))))
                .andExpect(status().isOk());
        try (HttpClient http = HttpClient.newHttpClient()) {
            String id = findMessage(http, email, "Deine Einladung zur Virtual Art Gallery");
            JsonNode message = mailpitJson(http, "/api/v1/message/" + id);
            var match = Pattern.compile("/#/employee-activation/([a-zA-Z0-9_-]+)").matcher(message.path("Text").asText());
            assertTrue(match.find());
            assertTrue(message.path("HTML").asText().contains(match.group()));
            mvc.perform(post("/api/public/employee-activation").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("token", match.group(1), "password", password))))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(name, password))).andExpect(status().isOk());
        }
    }

    private String loginBody(String username, String password) throws Exception {
        return json.writeValueAsString(Map.of("username", username, "password", password));
    }

    private String findMessage(HttpClient http, String email, String subject) throws Exception {
        String query = "/api/v1/search?query=" + URLEncoder.encode("to:" + email, StandardCharsets.UTF_8);
        for (int attempt = 0; attempt < 20; attempt++) {
            for (JsonNode message : mailpitJson(http, query).path("messages")) {
                if (subject.equals(message.path("Subject").asText())) {
                    return message.path("ID").asText();
                }
            }
            Thread.sleep(150);
        }
        return fail("Die synthetische E-Mail ist in Mailpit nicht angekommen.");
    }

    private JsonNode mailpitJson(HttpClient http, String path) throws Exception {
        var request = HttpRequest.newBuilder(MAILPIT.resolve(path)).timeout(Duration.ofSeconds(5)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return json.readTree(response.body());
    }
}
