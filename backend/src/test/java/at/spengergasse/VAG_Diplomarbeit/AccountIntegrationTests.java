package at.spengergasse.VAG_Diplomarbeit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.repository.AddressRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.mockito.ArgumentCaptor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
@ActiveProfiles("test")
@SpringBootTest(properties="vag.demo-data=false") @AutoConfigureMockMvc @Transactional
@RecordApplicationEvents
class AccountIntegrationTests {
 @Autowired MockMvc mvc; @Autowired UserService users; @Autowired EmployeeService employees;
 @Autowired ApplicationEvents events;
 @Autowired RegistrationService registration;
 @Autowired ObjectMapper json;
 @Autowired AddressRepository addresses;
 @Autowired CustomerRepository customers;
 @Autowired CustomerService customerService;
 @Autowired LoginSessionService sessions;
 @Autowired PasswordEncoder passwords;
 @MockBean MailService mail;

 @ParameterizedTest
 @ValueSource(strings = {"username", "email", "firstname", "lastname", "birthdate", "phoneNumber",
         "street", "houseNumber", "zipCode", "city", "country"})
 void adminCannotCreateCustomerWithAnyRequiredFieldMissing(String missingField) throws Exception {
     var customer = validAdminCustomer();
     customer.remove(missingField);
     expectAdminCustomerRejected(customer);
 }

 @Test void adminCannotCreateCustomerWithEmptyOrPartialPayload() throws Exception {
     expectAdminCustomerRejected(json.createObjectNode());
     expectAdminCustomerRejected(json.createObjectNode()
             .put("username", "admin-create-customer-fixture")
             .put("email", "admin-create-customer@example.test"));
 }

 @ParameterizedTest
 @CsvSource({"phoneNumber, '   '", "street, '\u00a0\u00a0'", "email, 'not-an-email'",
         "birthdate, '2999-01-01'", "birthdate, '2000-02-30'", "phoneNumber, 'abc'", "zipCode, '0'"})
 void adminCannotCreateCustomerWithBlankOrInvalidValues(String field, String value) throws Exception {
     expectAdminCustomerRejected(validAdminCustomer().put(field, value));
 }

 @Test void onlyAdminCanCreateACompleteCustomer() throws Exception {
     var customer = validAdminCustomer();
     for (String role : Set.of("CUSTOMER", "EMPLOYEE")) {
         mvc.perform(post("/api/admin/accounts").param("role", "CUSTOMER")
                         .with(user("fixture-" + role).roles(role))
                         .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(customer)))
                 .andExpect(status().isForbidden());
     }
     mvc.perform(post("/api/admin/accounts").param("role", "CUSTOMER")
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(customer)))
             .andExpect(status().isUnauthorized());
     assertThat(users.getUserByUsername(customer.get("username").asText())).isEmpty();
     assertThat(events.stream(PasswordResetService.ResetMail.class)).isEmpty();

     mvc.perform(post("/api/admin/accounts").param("role", "CUSTOMER")
                     .with(user("fixture-admin").roles("ADMIN"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(customer)))
             .andExpect(status().isOk());

     var account = users.getUserByUsername(customer.get("username").asText()).orElseThrow();
     assertThat(account.getRoles()).containsExactly(Role.CUSTOMER);
     var profile = customers.findByUserId(account.getId()).orElseThrow();
     assertThat(profile.getPhoneNumber()).isEqualTo(customer.get("phoneNumber").asText());
     assertThat(profile.getAddress().getZipCode()).isEqualTo(customer.get("zipCode").asInt());
     assertThat(events.stream(PasswordResetService.ResetMail.class)).hasSize(1);
 }

 @Test void adminCreationDoesNotRequireCustomerFieldsForAdminOrEmployee() throws Exception {
     for (String role : Set.of("ADMIN", "EMPLOYEE")) {
         String username = "admin-create-" + role.toLowerCase(java.util.Locale.ROOT);
         var account = json.createObjectNode()
                 .put("username", username).put("email", username + "@example.test");
         if (role.equals("EMPLOYEE")) {
             account.put("firstname", "Test").put("lastname", "Employee");
         }
         mvc.perform(post("/api/admin/accounts").param("role", role)
                         .with(user("fixture-admin").roles("ADMIN"))
                         .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(account)))
                 .andExpect(status().isOk());
         assertThat(users.getUserByUsername(username).orElseThrow().getRoles()).containsExactly(Role.valueOf(role));
     }
 }

 private ObjectNode validAdminCustomer() {
     return json.createObjectNode()
             .put("username", "admin-create-customer-fixture")
             .put("email", "admin-create-customer@example.test")
             .put("firstname", "Test").put("lastname", "Customer")
             .put("birthdate", "2000-02-29").put("phoneNumber", "+431234567")
             .put("street", "Teststraße").put("houseNumber", "1a")
             .put("zipCode", 1010).put("city", "Wien").put("country", "Österreich");
 }

 private void expectAdminCustomerRejected(ObjectNode payload) throws Exception {
     long customerCount = customers.count();
     long addressCount = addresses.count();
     mvc.perform(post("/api/admin/accounts").param("role", "CUSTOMER")
                     .with(user("fixture-admin").roles("ADMIN"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload)))
             .andExpect(status().isBadRequest());
     assertThat(users.getUserByEmail("admin-create-customer@example.test")).isEmpty();
     assertThat(users.getUserByUsername("admin-create-customer-fixture")).isEmpty();
     assertThat(customers.count()).isEqualTo(customerCount);
     assertThat(addresses.count()).isEqualTo(addressCount);
     assertThat(events.stream(PasswordResetService.ResetMail.class)).isEmpty();
 }

 @Test void adminCanEditAnUnconfirmedCustomerWithoutAnAddress() throws Exception {
     var account = users.add("edit-customer-fixture", UUID.randomUUID().toString(),
             "edit-customer@example.test", Set.of(Role.CUSTOMER));
     account.setUnlocked(false);
     account.setActivationTokenHash("a".repeat(64));
     account.setActivationExpiresAt(Instant.now().plusSeconds(3600));
     users.update(account);
     customerService.add("Test", "Customer", null, null, null, account);

     var profile = json.createObjectNode().put("username", account.getUsername()).put("email", account.getEmail())
             .put("firstname", "Updated").put("lastname", "Customer");
     String endpoint = "/api/admin/accounts/" + account.getId();
     mvc.perform(put(endpoint).with(user("fixture-employee").roles("EMPLOYEE"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(profile)))
             .andExpect(status().isForbidden());
     mvc.perform(get(endpoint).with(user("fixture-admin").roles("ADMIN")))
             .andExpect(status().isOk()).andExpect(jsonPath("$.firstname").value("Test"));
     mvc.perform(put(endpoint).with(user("fixture-admin").roles("ADMIN"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(profile)))
             .andExpect(status().isBadRequest());
     var incompleteCustomer = customers.findByUserId(account.getId()).orElseThrow();
     assertThat(incompleteCustomer.getFirstname()).isEqualTo("Test");
     assertThat(incompleteCustomer.getAddress()).isNull();

     profile.put("birthdate", "1990-01-01").put("phoneNumber", "+431234567")
             .put("street", "Teststraße").put("houseNumber", "1")
             .put("zipCode", 1010).put("city", "Wien").put("country", "Österreich");
     mvc.perform(put(endpoint).with(user("fixture-admin").roles("ADMIN"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(profile)))
             .andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Wien"));
     assertThat(customers.findByUserId(account.getId()).orElseThrow().getAddress().getZipCode()).isEqualTo(1010);
     assertThat(account.isUnlocked()).isFalse();
     assertThat(account.getActivationTokenHash()).isNotNull();
 }

 @ParameterizedTest
 @ValueSource(strings = {"ADMIN", "EMPLOYEE", "CUSTOMER"})
 void adminCannotSaveAnAccountIfAnyFieldOfItsRoleIsMissing(String roleName) throws Exception {
     var role = Role.valueOf(roleName);
     var account = users.add("edit-required-" + roleName, UUID.randomUUID().toString(),
             "edit-required-" + roleName + "@example.test", Set.of(role));
     if (role == Role.EMPLOYEE) {
         employees.add(account, "Test", "Employee", "123");
     } else if (role == Role.CUSTOMER) {
         customerService.add("Test", "Customer", null, null, null, account);
     }
     var requiredFields = switch (role) {
         case ADMIN -> List.of("username", "email");
         case EMPLOYEE -> List.of("username", "email", "firstname", "lastname", "phoneNumber");
         case CUSTOMER -> List.of("username", "email", "firstname", "lastname", "phoneNumber",
                 "birthdate", "street", "houseNumber", "zipCode", "city", "country");
     };
     var complete = validAdminCustomer().put("username", "updated-" + roleName).put("email", account.getEmail())
             .retain(requiredFields);
     String endpoint = "/api/admin/accounts/" + account.getId();
     for (String requiredField : requiredFields) {
         var incomplete = complete.deepCopy();
         incomplete.remove(requiredField);
         mvc.perform(put(endpoint).with(user("fixture-admin").roles("ADMIN"))
                         .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(incomplete)))
                 .andExpect(status().isBadRequest());
     }
     var blankField = role == Role.ADMIN ? "username" : "phoneNumber";
     mvc.perform(put(endpoint).with(user("fixture-admin").roles("ADMIN"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(complete.deepCopy().put(blankField, " \u00a0 "))))
             .andExpect(status().isBadRequest());
     assertThat(users.getUserByUsername("updated-" + roleName)).isEmpty();
 }

 @ParameterizedTest
 @ValueSource(strings = {"ADMIN", "EMPLOYEE"})
 void adminCanEditOtherAccountsAndReadTheUpdatedNameInTheList(String role) throws Exception {
     var account = users.add("edit-" + role, UUID.randomUUID().toString(),
             "edit-" + role + "@example.test", Set.of(Role.valueOf(role)));
     var profile = json.createObjectNode().put("username", "updated-" + role).put("email", account.getEmail());
     if (role.equals("EMPLOYEE")) {
         employees.add(account, "Test", "Employee", "123");
         profile.put("firstname", "Updated").put("lastname", "Employee").put("phoneNumber", "456");
     }
     mvc.perform(put("/api/admin/accounts/" + account.getId()).with(user("fixture-admin").roles("ADMIN"))
                     .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(profile)))
             .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("updated-" + role))
             .andExpect(header().doesNotExist("X-VAG-Session-Token"));
     mvc.perform(get("/api/admin/accounts").with(user("fixture-admin").roles("ADMIN")))
             .andExpect(status().isOk()).andExpect(jsonPath("$[*].username").value(org.hamcrest.Matchers.hasItem("updated-" + role)));
 }

 @Test void adminCanStillOpenTheAccountsListAfterRenamingTheirOwnLogin() throws Exception {
     String password = UUID.randomUUID().toString();
     var account = users.add("self-rename-fixture", password, "self-rename@example.test", Set.of(Role.ADMIN));
     var login = json.createObjectNode().put("username", account.getUsername()).put("password", password);
     var session = mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON)
                     .content(json.writeValueAsString(login)))
             .andExpect(status().isOk()).andReturn();
     String previousToken = json.readTree(session.getResponse().getContentAsString()).get("token").asText();
     var profile = json.createObjectNode().put("username", "renamed-admin-fixture").put("email", account.getEmail());
     var updated = mvc.perform(put("/api/admin/accounts/" + account.getId())
                     .header("Authorization", "Bearer " + previousToken).contentType(MediaType.APPLICATION_JSON)
                     .content(json.writeValueAsString(profile)))
             .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("renamed-admin-fixture"))
             .andExpect(header().string("Cache-Control", "no-store"))
             .andExpect(header().exists("X-VAG-Session-Token")).andReturn();

     mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + previousToken))
             .andExpect(status().isUnauthorized());
     mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer "
                     + updated.getResponse().getHeader("X-VAG-Session-Token")))
             .andExpect(status().isOk())
             .andExpect(jsonPath("$[*].username").value(org.hamcrest.Matchers.hasItem("renamed-admin-fixture")));
 }

 @ParameterizedTest
 @ValueSource(strings = {"CUSTOMER", "EMPLOYEE", "ADMIN"})
 void adminCanGenerateAPasswordForAnActiveAccountOfAnyRole(String role) throws Exception {
     String username = "generated-" + role;
     String previousPassword = UUID.randomUUID().toString();
     var account = users.add(username, previousPassword, username + "@example.test", Set.of(Role.valueOf(role)));
     account.setResetRequestedAt(Instant.now());
     account.setResetExpiresAt(Instant.now().plusSeconds(120));
     account.setResetTokenHash("a".repeat(64));
     users.update(account);
     String previousToken = loginToken(username, previousPassword);

     mvc.perform(post("/api/admin/accounts/" + account.getId() + "/generated-password")
                     .with(user("fixture-admin").roles("ADMIN")))
             .andExpect(status().isNoContent()).andExpect(content().string(""));

     var sentPassword = ArgumentCaptor.forClass(String.class);
     verify(mail).sendGeneratedAccountPassword(eq(account.getEmail()), sentPassword.capture());
     var updated = users.getUserByUsername(username).orElseThrow();
     assertThat(passwords.matches(sentPassword.getValue(), updated.getPassword())).isTrue();
     assertThat(passwords.matches(previousPassword, updated.getPassword())).isFalse();
     assertThat(updated.getResetTokenHash()).isNull();
     assertThat(updated.getResetExpiresAt()).isNull();
     assertThat(updated.getResetRequestedAt()).isNull();
     assertThat(updated.getRoles()).containsExactly(Role.valueOf(role));
     assertThat(updated.isUnlocked()).isTrue();
     mvc.perform(get("/api/me").header("Authorization", "Bearer " + previousToken))
             .andExpect(status().isUnauthorized());
     mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON)
                     .content(json.writeValueAsString(Map.of("username", username, "password", previousPassword))))
             .andExpect(status().isUnauthorized());
     assertThat(loginToken(username, sentPassword.getValue()).isBlank()).isFalse();
 }

 @Test void passwordGenerationRejectsOtherRolesAndUnavailableAccounts() throws Exception {
     var locked = users.add("generated-locked", UUID.randomUUID().toString(),
             "generated-locked@example.test", Set.of(Role.EMPLOYEE));
     locked.setUnlocked(false);
     users.update(locked);
     var pending = users.add("generated-pending", UUID.randomUUID().toString(),
             "generated-pending@example.test", Set.of(Role.CUSTOMER));
     pending.setActivationTokenHash("b".repeat(64));
     pending.setActivationExpiresAt(Instant.now().plusSeconds(120));
     users.update(pending);

     for (var account : List.of(locked, pending)) {
         String endpoint = "/api/admin/accounts/" + account.getId() + "/generated-password";
         mvc.perform(post(endpoint).with(user("fixture-employee").roles("EMPLOYEE")))
                 .andExpect(status().isForbidden());
         mvc.perform(post(endpoint).with(user("fixture-admin").roles("ADMIN")))
                 .andExpect(status().isConflict());
     }
     mvc.perform(get("/api/admin/accounts").with(user("fixture-admin").roles("ADMIN")))
             .andExpect(status().isOk())
             .andExpect(jsonPath("$[?(@.username == 'generated-pending')].activationPending")
                     .value(org.hamcrest.Matchers.hasItem(true)))
             .andExpect(jsonPath("$[*].activationTokenHash").isEmpty())
             .andExpect(jsonPath("$[*].password").isEmpty());
     verifyNoInteractions(mail);
 }

 @Test
 @Transactional(propagation = Propagation.NOT_SUPPORTED)
 void failedPasswordDeliveryPreservesTheOldPasswordAndSession() throws Exception {
     String username = "generated-delivery-failure-" + UUID.randomUUID();
     String password = UUID.randomUUID().toString();
     var account = users.add(username, password, username + "@example.test", Set.of(Role.ADMIN));
     try {
         String token = loginToken(username, password);
         doThrow(new MailSendException("SMTP unavailable")).when(mail).sendGeneratedAccountPassword(eq(account.getEmail()), anyString());
         mvc.perform(post("/api/admin/accounts/" + account.getId() + "/generated-password")
                         .header("Authorization", "Bearer " + token))
                 .andExpect(status().isServiceUnavailable());
         var updated = users.getUserByUsername(username).orElseThrow();
         assertThat(passwords.matches(password, updated.getPassword())).isTrue();
         mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                 .andExpect(status().isOk());
     } finally {
         sessions.revokeAll(account.getId());
         users.delete(account.getId());
     }
 }

 private String loginToken(String username, String password) throws Exception {
     var response = mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON)
                     .content(json.writeValueAsString(Map.of("username", username, "password", password))))
             .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString()).andReturn();
     return json.readTree(response.getResponse().getContentAsString()).get("token").asText();
 }

 @Test void adminPasswordChangeRevokesTheOldTokenAndRequiresTheNewPassword() throws Exception {
     String name = "password-change-admin-fixture";
     String oldPassword = UUID.randomUUID().toString();
     String newPassword = UUID.randomUUID().toString();
     users.add(name, oldPassword, "password-change-admin@example.test", Set.of(Role.ADMIN));

     String oldLogin = json.writeValueAsString(Map.of("username", name, "password", oldPassword));
     var session = mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(oldLogin))
             .andExpect(status().isOk()).andReturn();
     String bearer = "Bearer " + json.readTree(session.getResponse().getContentAsString()).get("token").asText();

     String change = json.writeValueAsString(Map.of("oldPassword", oldPassword, "newPassword", newPassword));
     mvc.perform(post("/api/profile/password").header("Authorization", bearer)
                     .contentType(MediaType.APPLICATION_JSON).content(change))
             .andExpect(status().isOk());
     mvc.perform(get("/api/profile").header("Authorization", bearer)).andExpect(status().isUnauthorized());
     mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(oldLogin))
             .andExpect(status().isUnauthorized());

     String newLogin = json.writeValueAsString(Map.of("username", name, "password", newPassword));
     mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(newLogin))
             .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
 }

 @Test void employeeCanChangeOwnProfileButNotIdentity()throws Exception{
 var u=users.add("migration-test-employee","testPassword123","fixture-1@example.test",java.util.Set.of(Role.EMPLOYEE));employees.add(u,"Test","Employee","123");
 mvc.perform(put("/api/profile").with(user(u.getUsername()).roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"fixture-2@example.test\",\"username\":\"admin\",\"registrationNumber\":\"AADM500000\",\"firstname\":\"Updated\",\"lastname\":\"Employee\",\"phoneNumber\":\"456\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.username").value("migration-test-employee")).andExpect(jsonPath("$.firstname").value("Updated"));
 mvc.perform(post("/api/profile/password").with(user(u.getUsername()).roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"oldPassword\":\"wrong\",\"newPassword\":\"newPassword123\"}")).andExpect(status().isBadRequest());
 mvc.perform(post("/api/profile/password").with(user(u.getUsername()).roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"oldPassword\":\"testPassword123\",\"newPassword\":\"newPassword123\"}")).andExpect(status().isOk());
 }
 @ParameterizedTest
 @ValueSource(strings = {"username", "email", "password", "firstname", "lastname", "birthdate",
         "phoneNumber", "street", "houseNumber", "zipCode", "city", "country", "privacyAcknowledged"})
 void selfRegistrationRejectsEveryMissingField(String field) throws Exception {
     var registration = validSelfRegistration();
     registration.remove(field);
     expectSelfRegistrationRejected(registration);
 }

 @ParameterizedTest
 @CsvSource({"email, 'ungueltig'", "phoneNumber, '---'", "birthdate, '2999-01-01'",
         "firstname, '   '", "password, '1234567'", "password, '        '"})
 void selfRegistrationRejectsMalformedFields(String field, String value) throws Exception {
     expectSelfRegistrationRejected(validSelfRegistration().put(field, value));
 }

 private ObjectNode validSelfRegistration() {
     return validAdminCustomer().put("username", "self-registration-validation")
             .put("email", "self-registration@example.test")
             .put("password", "synthetic-password")
             .put("privacyAcknowledged", true);
 }

 private void expectSelfRegistrationRejected(ObjectNode payload) throws Exception {
     long customerCount = customers.count();
     long addressCount = addresses.count();
     mvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON)
                     .content(json.writeValueAsString(payload)))
             .andExpect(status().isBadRequest());
     assertThat(users.getUserByUsername("self-registration-validation")).isEmpty();
     assertThat(users.getUserByEmail("self-registration@example.test")).isEmpty();
     assertThat(customers.count()).isEqualTo(customerCount);
     assertThat(addresses.count()).isEqualTo(addressCount);
     assertThat(events.stream(RegistrationService.ActivationMail.class)).isEmpty();
 }

 @Test
 @Transactional(propagation = Propagation.NOT_SUPPORTED)
 void employeeInvitationRequiresAdminAndSingleUsePasswordSetup() throws Exception {
     String name = "invite-" + UUID.randomUUID();
     String email = name + "@example.test";
     String body = json.writeValueAsString(Map.of("username", name, "email", email,
             "firstname", "Test", "lastname", "Team"));
     String create = "/api/admin/accounts?role=EMPLOYEE";
     for (String role : Set.of("CUSTOMER", "EMPLOYEE")) {
         mvc.perform(post(create).with(user("fixture").roles(role)).contentType(MediaType.APPLICATION_JSON).content(body))
                 .andExpect(status().isForbidden());
     }
     mvc.perform(post(create).with(user("fixture").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(body))
             .andExpect(status().isOk());
     var link = ArgumentCaptor.forClass(String.class);
     verify(mail).sendEmployeeInvitation(eq(email), eq(name), link.capture());
     assertThat(link.getValue()).contains("/#/employee-activation/");
     String token = link.getValue().substring(link.getValue().lastIndexOf('/') + 1);
     var account = users.getUserByUsername(name).orElseThrow();
     assertThat(account.isUnlocked()).isFalse();
     assertThat(account.getActivationExpiresAt()).isBetween(Instant.now().plusSeconds(86300), Instant.now().plusSeconds(86400));
     String activate = "/api/public/employee-activation";
     String password = UUID.randomUUID().toString();
     String request = json.writeValueAsString(Map.of("token", token, "password", password));
     String login = json.writeValueAsString(Map.of("username", name, "password", password));
     mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(login))
             .andExpect(status().is4xxClientError());
     mvc.perform(post("/api/public/activate").contentType(MediaType.APPLICATION_JSON).content(request))
             .andExpect(status().isBadRequest());
     mvc.perform(post(activate).contentType(MediaType.APPLICATION_JSON).content(request.replace(password, "short")))
             .andExpect(status().isBadRequest());
     mvc.perform(post(activate).contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isOk());
     mvc.perform(post(activate).contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isBadRequest());
     mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(login)).andExpect(status().isOk());
 }

 @Test void expiredEmployeeInvitationCanBeReissued() throws Exception {
     var account = users.add("expired-invitation", UUID.randomUUID().toString(), "expired-team@example.test", Set.of(Role.EMPLOYEE));
     registration.inviteEmployee(account);
     String link = events.stream(RegistrationService.EmployeeInvitation.class).findFirst().orElseThrow().link();
     account.setActivationExpiresAt(Instant.now().minusSeconds(1));
     String request = json.writeValueAsString(Map.of("token", link.substring(link.lastIndexOf('/') + 1),
             "password", UUID.randomUUID().toString()));
     mvc.perform(post("/api/public/employee-activation").contentType(MediaType.APPLICATION_JSON).content(request))
             .andExpect(status().isBadRequest());
     assertThat(account.isUnlocked()).isFalse();
     registration.resend(account.getEmail());
     assertThat(events.stream(RegistrationService.EmployeeInvitation.class).map(RegistrationService.EmployeeInvitation::link)
             .distinct()).hasSize(2);
 }

 @Test void registrationAndLogin()throws Exception{
 String registration = """
         {"username":"migration-test-customer","password":"testPassword123","privacyAcknowledged":true,
          "email":"fixture-3@example.test","firstname":"Test","lastname":"Customer","birthdate":"1990-01-01","phoneNumber":"+431234567",
          "street":"Teststraße","houseNumber":"1","zipCode":1010,"city":"Wien","country":"Österreich"}
         """;
 String login = """
         {"username":"migration-test-customer","password":"testPassword123"}
         """;
 mvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(registration))
     .andExpect(status().isOk());
 mvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(registration))
     .andExpect(status().isConflict());
 mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(login))
     .andExpect(status().is4xxClientError());
 String link = events.stream(RegistrationService.ActivationMail.class).findFirst().orElseThrow().link();
 String token = link.substring(link.lastIndexOf('/') + 1);
 String confirmation = "{\"token\":\"" + token + "\"}";
 mvc.perform(post("/api/public/activate").contentType(MediaType.APPLICATION_JSON).content(confirmation))
     .andExpect(status().isOk());
 mvc.perform(post("/api/public/activate").contentType(MediaType.APPLICATION_JSON).content(confirmation))
     .andExpect(status().isBadRequest());
 mvc.perform(post("/api/public/login").contentType(MediaType.APPLICATION_JSON).content(login))
     .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
 }
}
