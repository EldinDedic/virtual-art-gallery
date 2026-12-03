package at.spengergasse.VAG_Diplomarbeit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NewsIntegrationTests {
    @Autowired private MockMvc mvc;

    @Test
    void onlyStaffCanWriteAndOnlyPublishedNewsIsPublic() throws Exception {
        var draft = """
                {"title":"Fiktive Ausstellung","content":"Meldung eines Testateliers.","published":false}
                """;
        mvc.perform(post("/api/staff/news").with(user("buyer").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(draft))
                .andExpect(status().isForbidden());
        var created = mvc.perform(post("/api/staff/news").with(user("editor").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(draft))
                .andExpect(status().isCreated()).andReturn();
        var id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/public/news"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/api/staff/news/" + id).with(user("editor").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(draft.replace("false", "true")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/public/news"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Fiktive Ausstellung"));
    }

    @Test
    void registrationRejectsMissingPrivacyAcknowledgement() throws Exception {
        mvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"demo-privacy-test","email":"demo@example.test","password":"synthetic-only",
                 "firstname":"Demo","lastname":"Kunde","birthdate":"1990-01-01","phoneNumber":"+431234567",
                 "street":"Testgasse","houseNumber":"1","zipCode":1010,"city":"Wien","country":"Österreich"}
                """)).andExpect(status().isBadRequest());
    }
}
