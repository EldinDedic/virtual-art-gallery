package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private CustomerRepository customers;
    @Autowired private ArtworkRepository artworks;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate sql;

    private Long artworkId;

    @BeforeEach
    void setup() {
        createCustomer("owner");
        createCustomer("other");
        artworkId = artworks.save(Artwork.builder()
                .title("Synthetisches Testwerk").availabilityStatus(AvailabilityStatus.BOTH)
                .price(125).rentPrice(15).build()).getId();
    }

    @Test
    void approvedCheckoutPersistsOnceAndIsVisibleOnlyInOwnerHistory() throws Exception {
        UUID requestId = UUID.randomUUID();
        String approved = purchase(requestId, "APPROVED", 125);

        mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(approved))
                .andExpect(status().isOk()).andExpect(jsonPath("$.order.total").value(125));
        mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(approved))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("APPROVED"));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/orders").with(user("other").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/orders/checkout").with(user("other").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(purchase(UUID.randomUUID(), "APPROVED", 125)))
                .andExpect(status().isConflict());
    }

    @Test
    void staffCannotDeleteAnArtworkWithOrderHistory() throws Exception {
        mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(purchase(UUID.randomUUID(), "APPROVED", 125)))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/artworks/" + artworkId).with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isConflict());
    }

    @Test
    void declinedAndCancelledScenariosCreateNoOrders() throws Exception {
        for (var outcome : Set.of("DECLINED", "CANCELLED")) {
            mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(purchase(UUID.randomUUID(), outcome, 125)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value(outcome));
        }
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsClientPriceAndExcessiveRental() throws Exception {
        mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(purchase(UUID.randomUUID(), "APPROVED", 1)))
                .andExpect(status().isConflict());

        var from = next(DayOfWeek.MONDAY);
        var longRental = """
                {"requestId":"%s","outcome":"APPROVED","expectedTotal":465,
                 "items":[{"artworkId":%d,"type":"RENTING","rentFrom":"%s","rentThrough":"%s"}]}
                """.formatted(UUID.randomUUID(), artworkId, from, from.plusDays(30));
        mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(longRental))
                .andExpect(status().isBadRequest());

        var availability = "/api/orders/rental-availability/" + artworkId;
        mvc.perform(get(availability).with(user("owner").roles("CUSTOMER"))
                        .param("from", from.toString()).param("through", from.plusDays(29).toString()))
                .andExpect(status().isNoContent());
        mvc.perform(get(availability).with(user("owner").roles("CUSTOMER"))
                        .param("from", from.toString()).param("through", from.plusDays(30).toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(purchase(UUID.randomUUID(), "APPROVED", 125)))
                .andExpect(status().isOk());
        mvc.perform(get(availability).with(user("other").roles("CUSTOMER"))
                        .param("from", from.toString()).param("through", from.toString()))
                .andExpect(status().isConflict());
    }

    @Test
    void weekendRentalStartsOnFridayAndEndsNoEarlierThanSunday() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        var saturday = friday.plusDays(1);
        var sunday = friday.plusDays(2);
        verifyRental("owner", friday, friday, 400);
        verifyRental("owner", friday, saturday, 400);
        verifyRental("owner", saturday, sunday, 400);
        verifyRental("owner", sunday, sunday.plusDays(1), 400);
        verifyRental("owner", friday, sunday, 204);
        rent("owner", friday, saturday, 30).andExpect(status().isBadRequest());
        rent("owner", friday, sunday, 45).andExpect(status().isOk())
                .andExpect(jsonPath("$.order.total").value(45))
                .andExpect(jsonPath("$.order.items[0].rentThrough").value(sunday.toString()));
    }

    @Test
    void pickupDayBlocksDifferentAccountsAndSameCustomerStartsANewPaidRental() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        var sunday = friday.plusDays(2);
        var monday = sunday.plusDays(1);
        var tuesday = sunday.plusDays(2);
        rent("owner", friday, sunday, 45).andExpect(status().isOk());

        mvc.perform(get("/api/orders/rental-calendar/" + artworkId).with(user("other").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rentable").value(true))
                .andExpect(jsonPath("$.blockedPeriods[0].from").value(friday.minusDays(1).toString()))
                .andExpect(jsonPath("$.blockedPeriods[0].through").value(monday.toString()))
                .andExpect(jsonPath("$.blockedPeriods[0].customerId").doesNotExist());
        mvc.perform(get("/api/orders/rental-calendar/" + artworkId).with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockedPeriods[0].through").value(sunday.toString()));

        verifyRental("other", monday, monday, 409);
        rent("other", monday, monday, 15).andExpect(status().isConflict());
        verifyRental("other", tuesday, tuesday, 204);
        verifyRental("owner", monday, monday, 204);
        rent("owner", monday, monday, 15).andExpect(status().isOk());
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].items[0].rentThrough").value(sunday.toString()));
    }

    @Test
    void earlierRentalMustAlsoLeaveAPickupDayBeforeADifferentCustomersExistingRental() throws Exception {
        var monday = next(DayOfWeek.MONDAY);
        var wednesday = monday.plusDays(2);
        var thursday = monday.plusDays(3);
        rent("other", thursday, thursday, 15).andExpect(status().isOk());
        verifyRental("owner", monday, monday.plusDays(1), 204);
        verifyRental("owner", wednesday, wednesday, 409);
        verifyRental("other", wednesday, wednesday, 204);
    }

    private LocalDate next(DayOfWeek weekday) {
        return LocalDate.now(ZoneId.of("Europe/Vienna")).with(TemporalAdjusters.nextOrSame(weekday));
    }

    private void verifyRental(String username, LocalDate from, LocalDate through, int statusCode) throws Exception {
        mvc.perform(get("/api/orders/rental-availability/" + artworkId).with(user(username).roles("CUSTOMER"))
                        .param("from", from.toString()).param("through", through.toString()))
                .andExpect(status().is(statusCode));
    }

    private ResultActions rent(String username, LocalDate from, LocalDate through, int total) throws Exception {
        return mvc.perform(post("/api/orders/checkout").with(user(username).roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"requestId":"%s","outcome":"APPROVED","expectedTotal":%d,
                         "items":[{"artworkId":%d,"type":"RENTING","rentFrom":"%s","rentThrough":"%s"}]}
                        """.formatted(UUID.randomUUID(), total, artworkId, from, through)));
    }

    @Test
    void onlyStaffMayReadAndUpdateAllOrders() throws Exception {
        var first = mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(purchase(UUID.randomUUID(), "APPROVED", 125)))
                .andExpect(status().isOk()).andReturn();
        var id = com.jayway.jsonpath.JsonPath.read(first.getResponse().getContentAsString(), "$.order.id");
        var action = "{\"action\":\"ACCEPT\"}";

        mvc.perform(get("/api/staff/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/staff/orders/" + id).with(user("owner").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(action))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/staff/orders/" + id).with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(action))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROCESSION"));
    }

    @Test
    void adminDeletesCustomerAndOnlyTheirOrdersAndPositions() throws Exception {
        var target = users.findByUsername("owner").orElseThrow();
        var admin = createUser("account-delete-admin", Role.ADMIN);
        var secondArtwork = artworks.save(Artwork.builder()
                .title("Zweites Testwerk").availabilityStatus(AvailabilityStatus.BUYING)
                .price(125).build());
        var otherArtwork = artworks.save(Artwork.builder()
                .title("Testwerk eines anderen Kunden").availabilityStatus(AvailabilityStatus.BUYING)
                .price(125).build());
        long firstOrder = approvedPurchase("owner", artworkId);
        long secondOrder = approvedPurchase("owner", secondArtwork.getId());
        long otherOrder = approvedPurchase("other", otherArtwork.getId());
        // A separate HTTP request does not share the checkout's managed entities.
        entityManager.flush();
        entityManager.clear();
        String endpoint = "/api/admin/accounts/" + target.getId();

        mvc.perform(delete(endpoint).param("deleteOrders", "true").with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();

        assertThat(users.existsById(target.getId())).isFalse();
        assertThat(customers.findByUserId(target.getId())).isEmpty();
        assertThat(orderCount(firstOrder)).isZero();
        assertThat(orderCount(secondOrder)).isZero();
        assertThat(positionCount(firstOrder)).isZero();
        assertThat(positionCount(secondOrder)).isZero();
        assertThat(orderCount(otherOrder)).isEqualTo(1);
        assertThat(positionCount(otherOrder)).isEqualTo(1);
        assertThat(users.findByUsername("other")).isPresent();
        assertThat(artworks.existsById(artworkId)).isTrue();
        mvc.perform(delete(endpoint).with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingAccountsRequiresAdminAndExplicitOrderConfirmation() throws Exception {
        var target = users.findByUsername("owner").orElseThrow();
        var admin = createUser("account-delete-admin", Role.ADMIN);
        long orderId = approvedPurchase("owner", artworkId);
        String endpoint = "/api/admin/accounts/" + target.getId();

        mvc.perform(delete(endpoint).param("deleteOrders", "true"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(endpoint).param("deleteOrders", "true").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(delete(endpoint).param("deleteOrders", "true").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/accounts/" + admin.getId()).param("deleteOrders", "true")
                        .with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(delete(endpoint).with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isConflict());
        assertThat(users.existsById(admin.getId())).isTrue();
        assertThat(users.existsById(target.getId())).isTrue();
        assertThat(orderCount(orderId)).isEqualTo(1);
        assertThat(positionCount(orderId)).isEqualTo(1);
    }

    private long approvedPurchase(String username, long id) throws Exception {
        var result = mvc.perform(post("/api/orders/checkout").with(user(username).roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId":"%s","outcome":"APPROVED","expectedTotal":125,
                                 "items":[{"artworkId":%d,"type":"BUYING"}]}
                                """.formatted(UUID.randomUUID(), id)))
                .andExpect(status().isOk()).andReturn();
        Number orderId = JsonPath.read(result.getResponse().getContentAsString(), "$.order.id");
        return orderId.longValue();
    }

    private Integer orderCount(long orderId) {
        return sql.queryForObject("select count(*) from shopping_order where orderid = ?", Integer.class, orderId);
    }

    private Integer positionCount(long orderId) {
        return sql.queryForObject("select count(*) from orderposition where order_id = ?", Integer.class, orderId);
    }

    private void createCustomer(String username) {
        var customer = new Customer();
        customer.setUser(createUser(username, Role.CUSTOMER));
        customer.setFirstname("Demo");
        customer.setLastname("Kunde");
        customers.save(customer);
    }

    private User createUser(String username, Role role) {
        var account = new User();
        account.setUsername(username);
        account.setEmail(username + "@example.test");
        account.setPassword("{noop}test-only");
        account.setRoles(Set.of(role));
        account.setUnlocked(true);
        return users.save(account);
    }

    private String purchase(UUID requestId, String outcome, int expectedTotal) {
        return """
                {"requestId":"%s","outcome":"%s","expectedTotal":%d,
                 "items":[{"artworkId":%d,"type":"BUYING"}]}
                """.formatted(requestId, outcome, expectedTotal, artworkId);
    }
}
