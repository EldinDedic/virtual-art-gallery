package at.spengergasse.VAG_Diplomarbeit;
import at.spengergasse.VAG_Diplomarbeit.controller.SessionController;
import at.spengergasse.VAG_Diplomarbeit.security.*;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
@WebMvcTest(SessionController.class)
@Import({SecurityConfiguration.class,JwtAuthenticationFilter.class})
class ApiSecurityTests {
 @Autowired MockMvc mvc;
 @MockBean at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository repository;
 @MockBean JwtService jwt;
 @MockBean CustomUserDetailsService users;
 @Test void anonymousCannotReadProfile()throws Exception{mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());}
 @Test void authenticatedProfileHasNoPassword()throws Exception{mvc.perform(get("/api/me").with(user("customer").roles("CUSTOMER"))).andExpect(status().isOk()).andExpect(jsonPath("$.username").value("customer")).andExpect(jsonPath("$.password").doesNotExist());}
 @Test void customerCannotModifyArtists()throws Exception{mvc.perform(post("/api/admin/artists").with(user("customer").roles("CUSTOMER"))).andExpect(status().isForbidden());}
}

