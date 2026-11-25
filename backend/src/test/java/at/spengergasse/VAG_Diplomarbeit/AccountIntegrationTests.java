package at.spengergasse.VAG_Diplomarbeit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.*;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
@ActiveProfiles("test")
@SpringBootTest(properties="vag.demo-data=false") @AutoConfigureMockMvc @Transactional
class AccountIntegrationTests {
 @Autowired MockMvc mvc; @Autowired UserService users; @Autowired EmployeeService employees;
 @MockBean MailService mail;
 @Test void employeeCanChangeOwnProfileButNotIdentity()throws Exception{
 var u=users.add("migration-test-employee","testPassword123","fixture-1@example.test",java.util.Set.of(Role.EMPLOYEE));employees.add(u,"Test","Employee","123");
 mvc.perform(put("/api/profile").with(user(u.getUsername()).roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"fixture-2@example.test\",\"username\":\"admin\",\"registrationNumber\":\"AADM500000\",\"firstname\":\"Updated\",\"lastname\":\"Employee\",\"phoneNumber\":\"456\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.username").value("migration-test-employee")).andExpect(jsonPath("$.firstname").value("Updated"));
 mvc.perform(post("/api/profile/password").with(user(u.getUsername()).roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"oldPassword\":\"wrong\",\"newPassword\":\"newPassword123\"}")).andExpect(status().isBadRequest());
 mvc.perform(post("/api/profile/password").with(user(u.getUsername()).roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"oldPassword\":\"testPassword123\",\"newPassword\":\"newPassword123\"}")).andExpect(status().isOk());
 }
 @Test void registrationAndLogin()throws Exception{
 mvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"migration-test-customer\",\"password\":\"testPassword123\",\"privacyAcknowledged\":true,\"email\":\"fixture-3@example.test\",\"firstname\":\"Test\",\"lastname\":\"Customer\",\"birthdate\":\"1990-01-01\",\"street\":\"Teststraße\",\"houseNumber\":\"1\",\"zipCode\":1010,\"city\":\"Wien\",\"country\":\"Österreich\"}")).andExpect(status().isOk());
 mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"migration-test-customer\",\"password\":\"testPassword123\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
 }
}
