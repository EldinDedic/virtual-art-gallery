package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerArtworkInteractionIntegrationTests {
    private static final String CUSTOMER_ENDPOINT = "/api/customer/artwork-interactions";
    private static final String STAFF_ENDPOINT = "/api/staff/artwork-statistics";

    @Autowired MockMvc mvc;
    @Autowired ArtworkRepository artworks;
    @Autowired CustomerRepository customers;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;

    @Test
    void customersKeepSeparateStatesAndStaffSeeCurrentAggregates() throws Exception {
        long work = artwork("Artwork interaction test");
        long untouchedWork = artwork("Artwork without interactions");
        String first = customerToken("artwork-customer-one");
        String second = customerToken("artwork-customer-two");
        String third = customerToken("artwork-customer-three");

        interact(first, work, "view", null);
        interact(first, work, "view", null);
        interact(first, work, "rating", "{\"stars\":1}");
        interact(first, work, "rating", "{\"stars\":5}");
        interact(first, work, "favorite", "{\"favorite\":true}");
        interact(first, work, "favorite", "{\"favorite\":true}");
        interact(second, work, "rating", "{\"stars\":2}");
        interact(second, work, "favorite", "{\"favorite\":true}");
        interact(second, work, "favorite", "{\"favorite\":false}");
        interact(third, work, "favorite", "{\"favorite\":true}");

        mvc.perform(get(CUSTOMER_ENDPOINT).header(HttpHeaders.AUTHORIZATION, first))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].artworkId").value(work))
                .andExpect(jsonPath("$[0].stars").value(5))
                .andExpect(jsonPath("$[0].favorite").value(true))
                .andExpect(jsonPath("$[0].average").doesNotExist())
                .andExpect(jsonPath("$[0].viewers").doesNotExist());
        mvc.perform(get(CUSTOMER_ENDPOINT).header(HttpHeaders.AUTHORIZATION, second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].stars").value(2))
                .andExpect(jsonPath("$[0].favorite").value(false));
        mvc.perform(get("/api/public/artworks/" + work + "/rating"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        for (String role : Set.of("ADMIN", "EMPLOYEE")) {
            mvc.perform(get(STAFF_ENDPOINT).with(user("staff").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath(stat(work, "average")).value(3.5))
                    .andExpect(jsonPath(stat(work, "ratingCount")).value(2))
                    .andExpect(jsonPath(stat(work, "favorites")).value(2))
                    .andExpect(jsonPath(stat(work, "viewers")).value(3))
                    .andExpect(jsonPath(stat(untouchedWork, "average")).value(contains(nullValue())))
                    .andExpect(jsonPath(stat(untouchedWork, "viewers")).value(0));
        }
    }

    @Test
    void rejectsUnauthorizedRolesAndInvalidInputsWithoutRecordingAView() throws Exception {
        long work = artwork("Artwork authorization test");
        String customer = customerToken("artwork-customer-validation");
        String rating = CUSTOMER_ENDPOINT + "/" + work + "/rating";
        String favorite = CUSTOMER_ENDPOINT + "/" + work + "/favorite";

        mvc.perform(get(STAFF_ENDPOINT)).andExpect(status().isUnauthorized());
        mvc.perform(get(STAFF_ENDPOINT).header(HttpHeaders.AUTHORIZATION, customer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/artwork-statistics").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());
        for (String[] roles : List.of(new String[]{"ADMIN"}, new String[]{"EMPLOYEE"}, new String[]{"EMPLOYEE", "CUSTOMER"})) {
            var staff = user("staff").roles(roles);
            mvc.perform(get(CUSTOMER_ENDPOINT).with(staff)).andExpect(status().isForbidden());
            mvc.perform(put(rating).with(staff)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"stars\":3}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put(favorite).with(staff)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"favorite\":true}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/public/artworks/" + work + "/rating").with(staff)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"stars\":3}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put(favorite).contentType(MediaType.APPLICATION_JSON).content("{\"favorite\":true}"))
                .andExpect(status().isUnauthorized());

        for (String invalidStars : new String[]{"0", "6", "2.5", "\"3\"", "null"}) {
            mvc.perform(put(rating).header(HttpHeaders.AUTHORIZATION, customer)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"stars\":" + invalidStars + "}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put(favorite).header(HttpHeaders.AUTHORIZATION, customer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"favorite\":\"true\"}"))
                .andExpect(status().isBadRequest());
        interact(customer, work, "favorite", "{\"favorite\":false}");
        mvc.perform(get(CUSTOMER_ENDPOINT).header(HttpHeaders.AUTHORIZATION, customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(put(CUSTOMER_ENDPOINT + "/" + Long.MAX_VALUE + "/view")
                        .header(HttpHeaders.AUTHORIZATION, customer))
                .andExpect(status().isNotFound());
    }

    private long artwork(String title) {
        return artworks.save(Artwork.builder().title(title).build()).getId();
    }

    private String customerToken(String username) {
        var account = new User();
        account.setUsername(username);
        account.setEmail(username + "@example.test");
        account.setRoles(Set.of(Role.CUSTOMER));
        account.setUnlocked(true);
        var customer = new Customer();
        customer.setUser(users.save(account));
        customer.setFirstname("Demo");
        customer.setLastname("Customer");
        customers.saveAndFlush(customer);
        return "Bearer " + jwt.generateToken(username);
    }

    private void interact(String token, long work, String action, String body) throws Exception {
        var request = put(CUSTOMER_ENDPOINT + "/" + work + "/" + action).header(HttpHeaders.AUTHORIZATION, token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        mvc.perform(request).andExpect(status().isNoContent());
    }

    private String stat(long id, String field) {
        return "$[?(@.artworkId == " + id + ")]." + field;
    }
}
