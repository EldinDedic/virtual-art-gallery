package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
    private static final String SALE_CHECKS = "{\"checks\":[\"IDENTITY\",\"PAYMENT\",\"ARTWORK\",\"CONDITION\",\"RELEASE\"]}";
    private static final String RENTAL_CHECKS = "{\"checks\":[\"IDENTITY\",\"ORDER\",\"PAYMENT\",\"DEPOSIT\",\"ARTWORK\",\"CONDITION\",\"RELEASE\"]}";
    private static final String RETURN_CHECKS = "{\"checks\":[\"IDENTITY\",\"ORDER\",\"ARTWORK\",\"CONDITION\",\"COMPARISON\",\"DOCUMENTATION\"],\"condition\":\"NO_DAMAGE\"}";

    @TestConfiguration
    static class FixedClockConfiguration {
        @Bean
        @Primary
        Clock fixedBusinessClock() {
            return Clock.fixed(NOW, VIENNA);
        }
    }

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
        verifyBookingStatus(artworkId, "SOLD");
    }

    @Test
    void cancellingAPurchaseBeforeShipmentReleasesItsArtwork() throws Exception {
        long id = approvedPurchase("owner", artworkId);
        verifyBookingStatus(artworkId, "SOLD");
        changeStatus(id, "CANCEL").andExpect(status().isOk());
        verifyBookingStatus(artworkId, "AVAILABLE");
        approvedPurchase("other", artworkId);
        verifyBookingStatus(artworkId, "SOLD");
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

        var from = next(DayOfWeek.TUESDAY);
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
        rent("owner", friday, sunday, 170).andExpect(status().isOk())
                .andExpect(jsonPath("$.order.total").value(170))
                .andExpect(jsonPath("$.order.items[0].depositAmount").value(125))
                .andExpect(jsonPath("$.order.items[0].depositCharged").value(true))
                .andExpect(jsonPath("$.order.items[0].rentThrough").value(sunday.toString()));
    }

    @Test
    void fridayCannotEndARentalThatStartedEarlierInTheWeek() throws Exception {
        var wednesday = next(DayOfWeek.WEDNESDAY).plusWeeks(1);
        var thursday = wednesday.plusDays(1);
        var friday = wednesday.plusDays(2);
        verifyRental("owner", wednesday, thursday, 204);
        verifyRental("owner", wednesday, friday, 400);
        mvc.perform(get("/api/orders/rental-quote/" + artworkId).with(user("owner").roles("CUSTOMER"))
                        .param("from", wednesday.toString()).param("through", friday.toString()))
                .andExpect(status().isBadRequest());
        rent("owner", wednesday, friday, 170).andExpect(status().isBadRequest());
    }

    @Test
    void paidRentalBlocksOtherBookingsAndOnlyItsCustomerCanContinue() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        var sunday = friday.plusDays(2);
        var monday = sunday.plusDays(1);
        var tuesday = sunday.plusDays(2);
        verifyRental("owner", monday, monday, 400);
        rent("owner", friday, sunday, 170).andExpect(status().isOk())
                .andExpect(jsonPath("$.order.items[0].continuationAvailable").value(true));
        verifyBookingStatus(artworkId, "RENTED");
        mvc.perform(post("/api/orders/checkout").with(user("other").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(purchase(UUID.randomUUID(), "APPROVED", 125)))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/orders/rental-calendar/" + artworkId).with(user("other").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rentable").value(false))
                .andExpect(jsonPath("$.blockedPeriods").isEmpty())
                .andExpect(jsonPath("$.continuationStarts").isEmpty());
        mvc.perform(get("/api/orders/rental-calendar/" + artworkId).with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.continuationOnly").value(true))
                .andExpect(jsonPath("$.blockedPeriods[0].through").value(sunday.toString()))
                .andExpect(jsonPath("$.continuationStarts[0]").value(monday.toString()));

        verifyRental("other", monday, monday, 409);
        rent("other", monday, monday, 15).andExpect(status().isConflict());
        verifyRental("other", tuesday, tuesday, 409);
        verifyRental("owner", tuesday, tuesday, 409);
        verifyRental("owner", monday, monday, 204);
        quote("owner", monday, monday).andExpect(jsonPath("$.paidDeposit").value(125))
                .andExpect(jsonPath("$.total").value(15));
        rentalCheckout("owner", monday, monday, 15, "APPROVED", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.order.items[0].depositCharged").value(false))
                .andExpect(jsonPath("$.order.items[0].rentalContinuation").value(true));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].items[0].continuationAvailable").value(false))
                .andExpect(jsonPath("$[1].items[0].rentThrough").value(sunday.toString()));
    }

    @Test
    void paidFutureRentalAlsoBlocksAnEarlierRental() throws Exception {
        var tuesday = next(DayOfWeek.TUESDAY);
        var wednesday = tuesday.plusDays(1);
        var thursday = tuesday.plusDays(2);
        long id = paidOrderId(rent("other", thursday, thursday, 140));
        verifyRental("owner", tuesday, tuesday, 409);
        verifyRental("owner", wednesday, wednesday, 409);
        verifyRental("other", wednesday, wednesday, 409);
        changeStatus(id, "CANCEL").andExpect(status().isOk());
        verifyBookingStatus(artworkId, "AVAILABLE");
        verifyRental("owner", tuesday, tuesday, 204);
    }

    @Test
    void rejectedPaymentAndLegacyRentalDoNotProveAPaidDeposit() throws Exception {
        var tuesday = next(DayOfWeek.TUESDAY);
        quote("owner", tuesday, tuesday).andExpect(jsonPath("$.rentalAmount").value(15))
                .andExpect(jsonPath("$.depositDue").value(125)).andExpect(jsonPath("$.total").value(140));
        rent("owner", tuesday, tuesday, 15).andExpect(status().isConflict());
        rentalCheckout("owner", tuesday, tuesday, 140, "DECLINED").andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("DECLINED"));
        assertThat(sql.queryForObject("select count(*) from rental_deposit", Integer.class)).isZero();

        var first = paidOrderId(rent("owner", tuesday, tuesday, 140));
        entityManager.flush();
        sql.update("update orderposition set rental_deposit_id = null, deposit_charged = false, amount = 15 where order_id = ?", first);
        sql.update("update shopping_order set total_amount = 15 where orderid = ?", first);
        entityManager.clear();
        var wednesday = tuesday.plusDays(1);
        quote("owner", wednesday, wednesday).andExpect(jsonPath("$.continuation").value(true))
                .andExpect(jsonPath("$.depositDue").value(125)).andExpect(jsonPath("$.paidDeposit").doesNotExist());
    }

    @Test
    void holidayAdjacentBoundariesAreBlockedAndPublishedByMonth() throws Exception {
        var beforeHoliday = LocalDate.of(2027, 1, 5);
        var holiday = beforeHoliday.plusDays(1);
        var afterHoliday = holiday.plusDays(1);
        verifyRental("owner", beforeHoliday, beforeHoliday, 400);
        verifyRental("owner", afterHoliday, afterHoliday, 400);
        mvc.perform(get("/api/orders/rental-quote/" + artworkId).with(user("owner").roles("CUSTOMER"))
                        .param("from", beforeHoliday.toString()).param("through", beforeHoliday.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(status().reason("Wähle ein Mietende, auf das ein Rückgabetag folgt."));
        quote("owner", beforeHoliday, holiday)
                .andExpect(jsonPath("$.rentalAmount").value(30))
                .andExpect(jsonPath("$.deliveryOn").value("2027-01-04"))
                .andExpect(jsonPath("$.pickupOn").value("2027-01-07"));
        mvc.perform(get("/api/orders/rental-calendar/" + artworkId).with(user("owner").roles("CUSTOMER"))
                        .param("monthStart", "2027-01-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.holidays[0]").value("2027-01-01"))
                .andExpect(jsonPath("$.holidays[1]").value("2027-01-06"));
        mvc.perform(get("/api/orders/rental-calendar/" + artworkId).with(user("owner").roles("CUSTOMER"))
                        .param("monthStart", "2027-05-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.holidays[1]").value("2027-05-06"))
                .andExpect(jsonPath("$.holidays[2]").value("2027-05-17"))
                .andExpect(jsonPath("$.holidays[3]").value("2027-05-27"));
    }

    @Test
    void firstRentalKeepsTodayAndTomorrowFreeButDirectContinuationCanStartToday() throws Exception {
        var today = NOW.atZone(VIENNA).toLocalDate();
        var tomorrow = today.plusDays(1);
        var friday = today.plusDays(2);
        var sunday = friday.plusDays(2);
        for (var start : List.of(today, tomorrow)) {
            verifyRental("owner", start, start, 400);
            mvc.perform(get("/api/orders/rental-quote/" + artworkId).with(user("owner").roles("CUSTOMER"))
                            .param("from", start.toString()).param("through", start.toString()))
                    .andExpect(status().isBadRequest())
                    .andExpect(status().reason("Für eine neue Leihe muss der Abholtag am Vortag des Mietbeginns frühestens morgen liegen."));
            rent("owner", start, start, 140).andExpect(status().isBadRequest());
        }
        long id = paidOrderId(rent("owner", friday, sunday, 170)
                .andExpect(jsonPath("$.order.items[0].deliveryOn").value(tomorrow.toString())));
        entityManager.flush();
        sql.update("update orderposition set rentstarttime = ?, rentendtime = ? where order_id = ?",
                today.minusDays(2), today.minusDays(1), id);
        entityManager.clear();

        quote("owner", today, today).andExpect(jsonPath("$.continuation").value(true))
                .andExpect(jsonPath("$.deliveryOn").doesNotExist())
                .andExpect(jsonPath("$.paidDeposit").value(125));
        rent("owner", today, today, 15).andExpect(status().isOk());
    }

    @Test
    void paidRentalKeepsItsDatesAndMovesLegacyAppointmentsToServiceDays() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        var sunday = friday.plusDays(2);
        long id = paidOrderId(rent("owner", friday, sunday, 170)
                .andExpect(jsonPath("$.order.items[0].deliveryOn").value("2026-12-10"))
                .andExpect(jsonPath("$.order.items[0].pickupOn").value("2026-12-14")));
        entityManager.flush();
        sql.update("update orderposition set rentstarttime = ?, rentendtime = ? where order_id = ?",
                LocalDate.of(2027, 1, 7), LocalDate.of(2027, 1, 8), id);
        entityManager.clear();

        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].items[0].rentFrom").value("2027-01-07"))
                .andExpect(jsonPath("$[0].items[0].rentThrough").value("2027-01-08"))
                .andExpect(jsonPath("$[0].items[0].deliveryOn").value("2027-01-05"))
                .andExpect(jsonPath("$[0].items[0].pickupOn").value("2027-01-11"));
    }

    @Test
    void cancellingExtensionAfterPickupRestoresOriginalReturnObligation() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        var sunday = friday.plusDays(2);
        var monday = sunday.plusDays(1);
        long first = paidOrderId(rent("owner", friday, sunday, 170));
        long continuation = paidOrderId(rent("owner", monday, monday, 15));
        var handover = "/api/staff/orders/" + first + "/items/" + artworkId + "/handover";
        mvc.perform(post(handover).with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(simulated(handover, "RENTAL_PICKUP", RENTAL_CHECKS)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SHIPPED"));
        changeStatus(first, "CANCEL").andExpect(status().isConflict());
        changeStatus(continuation, "CANCEL").andExpect(status().isOk());
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[0].items[0].qrPurpose").value("RENTAL_RETURN"))
                .andExpect(jsonPath("$[0].items[0].scheduledReturnOn").value(monday.toString()));
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(first));
        verifyBookingStatus(artworkId, "RENTED");
    }

    @Test
    void lastPickupRequiresEmployeeAndTransferAnnouncementRequiresAdmin() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        var sunday = friday.plusDays(2);
        var monday = sunday.plusDays(1);
        long first = paidOrderId(rent("owner", friday, sunday, 170));
        String pickupCode = ownCode("RENTAL_PICKUP");
        long continuation = paidOrderId(rent("owner", monday, monday, 15)
                .andExpect(jsonPath("$.order.items[0].deliveryOn").doesNotExist())
                .andExpect(jsonPath("$.order.items[0].pickupOn").value(monday.plusDays(1).toString()))
                .andExpect(jsonPath("$.order.items[0].scheduledReturnOn").value(monday.plusDays(1).toString()))
                .andExpect(jsonPath("$.order.items[0].qrPurpose").value("RENTAL_PICKUP"))
                .andExpect(jsonPath("$.order.items[0].qrToken").value(pickupCode)));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].items[0].qrToken").value(pickupCode))
                .andExpect(jsonPath("$[1].items[0].qrToken").value(pickupCode));
        verifyCurrentReturnForAllRoles(monday.plusDays(1));
        mvc.perform(get("/api/orders").with(user("other").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/staff/orders/" + continuation + "/items/" + artworkId + "/scan")
                        .with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                        .content(scanBody("RENTAL_PICKUP", pickupCode)))
                .andExpect(status().isConflict());
        changeStatus(first, "SHIP").andExpect(status().isConflict());
        var today = NOW.atZone(VIENNA).toLocalDate();
        var handover = "/api/staff/orders/" + first + "/items/" + artworkId + "/handover";
        mvc.perform(post(handover).with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(withProof(RENTAL_CHECKS, "invalid"))).andExpect(status().isConflict());
        entityManager.flush();
        sql.update("update orderposition set rentstarttime = ? where order_id = ?", today.plusDays(1), first);
        entityManager.clear();
        mvc.perform(post(handover).with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(simulated(handover, "RENTAL_PICKUP", RENTAL_CHECKS))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].items[0].qrPurpose").value("RENTAL_RETURN"))
                .andExpect(jsonPath("$[0].items[0].qrToken").value(org.hamcrest.Matchers.not(pickupCode)))
                .andExpect(jsonPath("$[1].items[0].qrToken").doesNotExist());
        verifyCurrentReturnForAllRoles(monday.plusDays(1));
        changeStatus(continuation, "SHIP").andExpect(status().isConflict());
        changeStatus(continuation, "COMPLETE").andExpect(status().isConflict());
        var pickup = "/api/staff/orders/" + continuation + "/items/" + artworkId + "/pickup";
        var transfer = "/api/admin/orders/" + continuation + "/items/" + artworkId + "/deposit-transfer";
        mvc.perform(post(pickup).with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(withProof(RETURN_CHECKS, "invalid"))).andExpect(status().isConflict())
                .andExpect(status().reason("QR-Code bitte erneut scannen."));
        mvc.perform(post(transfer).with(user("admin").roles("ADMIN"))).andExpect(status().isConflict())
                .andExpect(status().reason("Für dieses Werk liegt keine gemeldete Rückgabe mit offener Kaution vor."));

        entityManager.flush();
        sql.update("update orderposition set rentstarttime = ?, rentendtime = ? where order_id = ?",
                today.minusDays(4), today.minusDays(2), first);
        sql.update("update orderposition set rentstarttime = ?, rentendtime = ? where order_id = ?",
                today.minusDays(1), today.minusDays(1), continuation);
        entityManager.clear();

        mvc.perform(post("/api/staff/orders/" + first + "/items/" + artworkId + "/pickup")
                        .with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                        .content(withProof(RETURN_CHECKS, "invalid"))).andExpect(status().isConflict());
        changeStatus(first, "COMPLETE").andExpect(status().isConflict());
        verifyBookingStatus(artworkId, "RENTED");
        var newStart = next(DayOfWeek.TUESDAY);
        verifyRental("other", newStart, newStart, 409);
        mvc.perform(post(pickup).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(post(pickup).with(user("owner").roles("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(post(pickup).with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(simulated(pickup, "RENTAL_RETURN", RETURN_CHECKS))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.items[0].pickupReportedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.items[0].continuationAvailable").value(false))
                .andExpect(jsonPath("$.items[0].refundInitiatedAt").doesNotExist());
        verifyBookingStatus(artworkId, "AVAILABLE");
        quote("other", newStart, newStart).andExpect(jsonPath("$.depositDue").value(125))
                .andExpect(jsonPath("$.paidDeposit").doesNotExist());
        rentalCheckout("owner", newStart, newStart, 140, "APPROVED", true).andExpect(status().isConflict());
        mvc.perform(get("/api/staff/orders").with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(continuation))
                .andExpect(jsonPath("$[0].items[0].pickupReportedAt").value(NOW.toString()));
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/orders/deposit-notices").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post(transfer).with(user("staff").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        mvc.perform(post(transfer).with(user("owner").roles("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(post(transfer).with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].refundInitiatedAt").value(NOW.toString()));
        mvc.perform(get("/api/orders/deposit-notices").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].orderId").value(continuation))
                .andExpect(jsonPath("$[0].amount").value(125))
                .andExpect(jsonPath("$[0].expiresAt").value(NOW.plus(3, ChronoUnit.DAYS).toString()));
        mvc.perform(get("/api/orders/deposit-notices").with(user("other").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        var expired = NOW.minus(3, ChronoUnit.DAYS);
        entityManager.flush();
        sql.update("update rental_deposit set refund_initiated_at = ?", OffsetDateTime.ofInstant(expired, ZoneOffset.UTC));
        entityManager.clear();
        mvc.perform(post(transfer).with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].refundInitiatedAt").value(expired.toString()));
        mvc.perform(get("/api/orders/deposit-notices").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertThat(sql.queryForObject("select count(*) from rental_deposit", Integer.class)).isEqualTo(1);
    }

    private ResultActions quote(String username, LocalDate from, LocalDate through) throws Exception {
        return mvc.perform(get("/api/orders/rental-quote/" + artworkId).with(user(username).roles("CUSTOMER"))
                        .param("from", from.toString()).param("through", through.toString()))
                .andExpect(status().isOk());
    }

    private long paidOrderId(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.order.id");
        return id.longValue();
    }

    private ResultActions changeStatus(long orderId, String action) throws Exception {
        return mvc.perform(patch("/api/staff/orders/" + orderId).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"" + action + "\"}"));
    }

    private LocalDate next(DayOfWeek weekday) {
        return NOW.atZone(VIENNA).toLocalDate().with(TemporalAdjusters.nextOrSame(weekday));
    }

    private void verifyRental(String username, LocalDate from, LocalDate through, int statusCode) throws Exception {
        mvc.perform(get("/api/orders/rental-availability/" + artworkId).with(user(username).roles("CUSTOMER"))
                        .param("from", from.toString()).param("through", through.toString()))
                .andExpect(status().is(statusCode));
    }

    private ResultActions rent(String username, LocalDate from, LocalDate through, int total) throws Exception {
        return rentalCheckout(username, from, through, total, "APPROVED");
    }

    private ResultActions rentalCheckout(String username, LocalDate from, LocalDate through, int total,
                                         String outcome) throws Exception {
        return rentalCheckout(username, from, through, total, outcome, false);
    }

    private ResultActions rentalCheckout(String username, LocalDate from, LocalDate through, int total,
                                         String outcome, boolean continuationOnly) throws Exception {
        return mvc.perform(post("/api/orders/checkout").with(user(username).roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"requestId":"%s","outcome":"%s","expectedTotal":%d,
                         "items":[{"artworkId":%d,"type":"RENTING","rentFrom":"%s","rentThrough":"%s","continuationOnly":%b}]}
                        """.formatted(UUID.randomUUID(), outcome, total, artworkId, from, through, continuationOnly)));
    }

    private void verifyBookingStatus(long id, String expected) throws Exception {
        var key = "$['" + id + "']";
        var bookings = mvc.perform(get("/api/public/artwork-bookings")).andExpect(status().isOk());
        if (expected.equals("AVAILABLE")) bookings.andExpect(jsonPath(key).doesNotExist());
        else bookings.andExpect(jsonPath(key).value(expected));
        mvc.perform(get("/api/public/artworks")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.artworkId == " + id + ")].bookingStatus").value(contains(expected)));
    }

    @Test
    void employeesCannotPlaceOrdersEvenWithAnAdditionalCustomerRole() throws Exception {
        for (String[] roles : List.of(new String[]{"EMPLOYEE"}, new String[]{"EMPLOYEE", "CUSTOMER"})) {
            mvc.perform(post("/api/orders/checkout").with(user("owner").roles(roles))
                    .contentType(MediaType.APPLICATION_JSON).content(purchase(UUID.randomUUID(), "APPROVED", 125)))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/orders").with(user("owner").roles(roles))).andExpect(status().isForbidden());
        }
        verifyBookingStatus(artworkId, "AVAILABLE");
    }

    @Test
    void paymentEnablesHandoverButOnlyAdminCanChangeOrderStatus() throws Exception {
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
        for (String decision : List.of("ACCEPT", "REJECT", "CANCEL")) {
            mvc.perform(patch("/api/staff/orders/" + id).with(user("staff").roles("EMPLOYEE"))
                            .contentType(MediaType.APPLICATION_JSON).content(action.replace("ACCEPT", decision)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PAID"))
                .andExpect(jsonPath("$[0].items[0].handoverReportable").value(true));
        for (String decision : List.of("ACCEPT", "REJECT")) {
            mvc.perform(patch("/api/staff/orders/" + id).with(user("admin").roles("ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content(action.replace("ACCEPT", decision)))
                    .andExpect(status().isConflict());
        }
        mvc.perform(patch("/api/staff/orders/" + id).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(action.replace("ACCEPT", "CANCEL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void individualInspectionsGateHandoverAndDamageReviewGatesDepositTransfer() throws Exception {
        var saleArtwork = artworks.save(Artwork.builder().title("Werk zum Kauf")
                .availabilityStatus(AvailabilityStatus.BUYING).price(125).build());
        var friday = next(DayOfWeek.FRIDAY);
        var sunday = friday.plusDays(2);
        long id = paidOrderId(mvc.perform(post("/api/orders/checkout").with(user("owner").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestId":"%s","outcome":"APPROVED","expectedTotal":295,
                         "items":[{"artworkId":%d,"type":"BUYING"},
                                  {"artworkId":%d,"type":"RENTING","rentFrom":"%s","rentThrough":"%s"}]}
                        """.formatted(UUID.randomUUID(), saleArtwork.getId(), artworkId, friday, sunday))));
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerFirstname").doesNotExist())
                .andExpect(jsonPath("$[0].customerLastname").doesNotExist());
        mvc.perform(get("/api/staff/orders").with(user("admin").roles("ADMIN")))
                .andExpect(jsonPath("$[0].customerFirstname").value("Demo"))
                .andExpect(jsonPath("$[0].customerLastname").value("Kunde"));
        var base = "/api/staff/orders/" + id + "/items/";
        var sale = base + saleArtwork.getId() + "/handover";
        var rental = base + artworkId + "/handover";
        var pickup = base + artworkId + "/pickup";
        var adminBase = "/api/admin/orders/" + id + "/items/" + artworkId;
        mvc.perform(post(sale).with(user("owner").roles("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                .content(SALE_CHECKS)).andExpect(status().isForbidden());
        mvc.perform(post(sale).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"checks\":[\"IDENTITY\"]}")).andExpect(status().isBadRequest());
        changeStatus(id, "SHIP").andExpect(status().isConflict());
        String rentalCode = ownCode("RENTAL_PICKUP");
        String saleCode = ownCode("SALE_PICKUP");
        assertThat(rentalCode).isNotEqualTo(saleCode);
        mvc.perform(post(base + saleArtwork.getId() + "/scan").with(user("staff").roles("EMPLOYEE"))
                .contentType(MediaType.APPLICATION_JSON).content(scanBody("SALE_PICKUP", rentalCode)))
                .andExpect(status().isConflict());
        mvc.perform(post(sale).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(simulated(sale, "SALE_PICKUP", SALE_CHECKS))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROCESSION"));
        changeStatus(id, "CANCEL").andExpect(status().isConflict());
        mvc.perform(post(rental).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(RENTAL_CHECKS, "invalid"))).andExpect(status().isConflict());
        var today = NOW.atZone(VIENNA).toLocalDate();
        entityManager.flush();
        sql.update("update orderposition set rentstarttime = ?, rentendtime = ? where order_id = ? and ordertyp = 'R'",
                today.minusDays(2), today.minusDays(1), id);
        entityManager.clear();
        mvc.perform(post(rental).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(simulated(rental, "RENTAL_PICKUP", RENTAL_CHECKS))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SHIPPED"));
        mvc.perform(post(pickup).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"checks\":[\"ORDER\"],\"condition\":\"MINOR_DAMAGE\"}")).andExpect(status().isBadRequest());
        String returnCode = ownCode("RENTAL_RETURN");
        assertThat(returnCode).isNotEqualTo(rentalCode);
        String scan = base + artworkId + "/scan";
        mvc.perform(post(scan).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(scanBody("RENTAL_RETURN", rentalCode))).andExpect(status().isConflict());
        var scanResult = mvc.perform(post(scan).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(scanBody("RENTAL_RETURN", returnCode))).andExpect(status().isOk()).andReturn();
        String returnProof = JsonPath.read(scanResult.getResponse().getContentAsString(), "$.proof");
        mvc.perform(post(pickup).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(RETURN_CHECKS.replace("\"IDENTITY\",", ""), returnProof))).andExpect(status().isBadRequest());
        var damage = RETURN_CHECKS.replace("NO_DAMAGE", "MINOR_DAMAGE").replace("}", ",\"notes\":\"Kratzer\"}");
        mvc.perform(post(pickup).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(damage, returnProof))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.items[?(@.artworkId == " + artworkId + ")].returnCondition").value(contains("MINOR_DAMAGE")))
                .andExpect(jsonPath("$.items[?(@.artworkId == " + artworkId + ")].returnNotes").value(contains("Kratzer")));
        mvc.perform(post(pickup).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(RETURN_CHECKS, returnProof))).andExpect(status().isConflict());
        mvc.perform(post(adminBase + "/deposit-transfer").with(user("admin").roles("ADMIN"))).andExpect(status().isConflict());
        mvc.perform(post(adminBase + "/damage-review").with(user("staff").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post(adminBase + "/damage-review").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(post(adminBase + "/deposit-transfer").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void staffListIncludesOutstandingWorkBeyondTheRecentFiftyOrders() throws Exception {
        var today = NOW.atZone(VIENNA).toLocalDate();
        var purchaseArtwork = artworks.save(Artwork.builder().title("Werk zur Abholung")
                .availabilityStatus(AvailabilityStatus.BUYING).price(125).build());
        long openPurchase = approvedPurchase("owner", purchaseArtwork.getId());
        var tuesday = next(DayOfWeek.TUESDAY);
        long legacyReturn = paidOrderId(rent("owner", tuesday, tuesday, 140));
        var customer = entityManager.find(OrderEntity.class, openPurchase).getCustomer();
        for (int i = 0; i < 51; i++) {
            entityManager.persist(OrderEntity.builder().customer(customer).dateOfOrder(today)
                    .orderStatus(OrderStatus.COMPLETED).totalAmount(BigDecimal.ZERO).orderPositionList(List.of()).build());
        }
        entityManager.flush();
        sql.update("update shopping_order set orderstatus = 'CM' where orderid = ?", legacyReturn);
        sql.update("update orderposition set rentstarttime = ?, rentendtime = ? where order_id = ?",
                today.minusDays(2), today.minusDays(1), legacyReturn);
        entityManager.clear();

        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(openPurchase));
        mvc.perform(get("/api/staff/orders").with(user("admin").roles("ADMIN")))
                .andExpect(jsonPath("$.length()").value(53));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(openPurchase));
    }

    @Test
    void adminCannotDeleteCustomersWithOrderHistoryEvenWithLegacyFlag() throws Exception {
        var target = users.findByUsername("owner").orElseThrow();
        var admin = createUser("account-delete-admin", Role.ADMIN);
        var secondArtwork = artworks.save(Artwork.builder()
                .title("Zweites Testwerk").availabilityStatus(AvailabilityStatus.BUYING)
                .price(125).build());
        var otherArtwork = artworks.save(Artwork.builder()
                .title("Testwerk eines anderen Kunden").availabilityStatus(AvailabilityStatus.BUYING)
                .price(125).build());
        var tuesday = next(DayOfWeek.TUESDAY);
        long firstOrder = paidOrderId(rent("owner", tuesday, tuesday, 140));
        long secondOrder = approvedPurchase("owner", secondArtwork.getId());
        long otherOrder = approvedPurchase("other", otherArtwork.getId());
        // A separate HTTP request does not share the checkout's managed entities.
        entityManager.flush();
        entityManager.clear();
        String endpoint = "/api/admin/accounts/" + target.getId();

        mvc.perform(delete(endpoint).param("deleteOrders", "true").with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isConflict());
        entityManager.flush();
        entityManager.clear();
        assertThat(users.existsById(target.getId())).isTrue();
        assertThat(customers.findByUserId(target.getId())).isPresent();
        assertThat(orderCount(firstOrder)).isEqualTo(1);
        assertThat(orderCount(secondOrder)).isEqualTo(1);
        assertThat(positionCount(firstOrder)).isEqualTo(1);
        assertThat(positionCount(secondOrder)).isEqualTo(1);
        assertThat(sql.queryForObject("select count(*) from rental_deposit", Integer.class)).isEqualTo(1);
        assertThat(orderCount(otherOrder)).isEqualTo(1);
        assertThat(positionCount(otherOrder)).isEqualTo(1);
        assertThat(users.findByUsername("other")).isPresent();
        assertThat(artworks.existsById(artworkId)).isTrue();
        verifyBookingStatus(secondArtwork.getId(), "SOLD");
        mvc.perform(delete(endpoint).with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isConflict());
    }

    @Test
    void deletingAccountsRequiresAdminAndNoOrders() throws Exception {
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

    private void verifyCurrentReturnForAllRoles(LocalDate expected) throws Exception {
        for (String role : List.of("CUSTOMER", "EMPLOYEE", "ADMIN")) {
            boolean customer = role.equals("CUSTOMER");
            var result = mvc.perform(get(customer ? "/api/orders" : "/api/staff/orders")
                            .with(user(customer ? "owner" : "staff").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].items[0].scheduledReturnOn").value(expected.toString()))
                    .andExpect(jsonPath("$[1].items[0].scheduledReturnOn").value(expected.toString()))
                    .andExpect(jsonPath("$[1].items[0].pickupOn").doesNotExist());
            if (role.equals("ADMIN")) result.andExpect(jsonPath("$[0].customerUsername").value("owner"));
            else result.andExpect(jsonPath("$[0].customerUsername").doesNotExist());
        }
    }

    private String ownCode(String purpose) throws Exception {
        var result = mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andReturn();
        List<String> codes = JsonPath.read(result.getResponse().getContentAsString(),
                "$[*].items[?(@.qrPurpose == '" + purpose + "')].qrToken");
        assertThat(codes).hasSize(1);
        return codes.getFirst();
    }

    private String scanBody(String purpose, String token) {
        return "{\"purpose\":\"" + purpose + "\",\"token\":\"" + token + "\"}";
    }

    private String withProof(String checks, String proof) {
        return checks.replace("{", "{\"proof\":\"" + proof + "\",");
    }

    private String simulated(String path, String purpose, String checks) throws Exception {
        var result = mvc.perform(post(path.substring(0, path.lastIndexOf('/')) + "/simulate")
                        .with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"" + purpose + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstname").value("Demo"))
                .andExpect(jsonPath("$.username").value("owner")).andReturn();
        return withProof(checks, JsonPath.read(result.getResponse().getContentAsString(), "$.proof"));
    }

    @Test
    void localPresentationAllowsEarlyPickupAndReturnWithSeparateChecks() throws Exception {
        var friday = next(DayOfWeek.FRIDAY);
        long id = paidOrderId(rent("owner", friday, friday.plusDays(2), 170));
        String base = "/api/staff/orders/" + id + "/items/" + artworkId;
        String code = ownCode("RENTAL_PICKUP");
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(jsonPath("$[0].items[0].handoverReportable").value(false))
                .andExpect(jsonPath("$[0].items[0].simulationAllowed").value(true));
        mvc.perform(post(base + "/scan").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(scanBody("RENTAL_PICKUP", "wrong")))
                .andExpect(status().isConflict());
        var result = mvc.perform(post(base + "/scan").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(scanBody("RENTAL_PICKUP", code)))
                .andExpect(status().isOk()).andReturn();
        String proof = JsonPath.read(result.getResponse().getContentAsString(), "$.proof");
        mvc.perform(post(base + "/handover").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(withProof(RENTAL_CHECKS, proof)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SHIPPED"));
        assertThat(ownCode("RENTAL_RETURN")).isNotEqualTo(code);
        mvc.perform(post(base + "/pickup").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(withProof(RETURN_CHECKS, proof)))
                .andExpect(status().isConflict());
        String body = simulated(base + "/pickup", "RENTAL_RETURN", RETURN_CHECKS);
        mvc.perform(post(base + "/pickup").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(post(base + "/pickup").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
    }

    @Test
    void scanAndProofAreBoundToEmployeeArtworkPurposeAndActiveOrder() throws Exception {
        long id = approvedPurchase("owner", artworkId);
        String base = "/api/staff/orders/" + id + "/items/" + artworkId;
        var history = mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(jsonPath("$[0].items[0].qrPurpose").value("SALE_PICKUP")).andReturn();
        String token = JsonPath.read(history.getResponse().getContentAsString(), "$[0].items[0].qrToken");
        String body = "{\"purpose\":\"SALE_PICKUP\",\"token\":\"" + token + "\"}";
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(jsonPath("$[0].items[0].qrToken").doesNotExist());
        mvc.perform(post(base + "/simulate").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstname").value("Demo"))
                .andExpect(jsonPath("$.proof").isNotEmpty());
        mvc.perform(post(base + "/simulate").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body.replace("SALE_PICKUP", "RENTAL_RETURN")))
                .andExpect(status().isConflict());
        mvc.perform(post(base + "/scan").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        for (String role : List.of("CUSTOMER", "ADMIN")) {
            for (String path : List.of("/scan", "/simulate", "/handover")) {
                mvc.perform(post(base + path).with(user("other").roles(role)).contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isForbidden());
            }
        }
        for (String invalid : List.of(body.replace(token, "wrong"), body.replace("SALE_PICKUP", "RENTAL_PICKUP"))) {
            mvc.perform(post(base + "/scan").with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                    .content(invalid)).andExpect(status().isConflict());
        }
        var result = mvc.perform(post(base + "/scan").with(user("staff").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderId").value(id))
                .andExpect(jsonPath("$.firstname").value("Demo")).andExpect(jsonPath("$.lastname").value("Kunde"))
                .andExpect(jsonPath("$.paymentStatus").value("SIMULATED")).andReturn();
        String proof = JsonPath.read(result.getResponse().getContentAsString(), "$.proof");
        String path = base + "/handover";
        mvc.perform(post(path).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(SALE_CHECKS)).andExpect(status().isBadRequest());
        mvc.perform(post(path).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(SALE_CHECKS, token))).andExpect(status().isConflict());
        mvc.perform(post(path).with(user("other-staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(SALE_CHECKS, proof))).andExpect(status().isConflict());
        mvc.perform(post(path).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(SALE_CHECKS.replace("\"IDENTITY\",", ""), proof))).andExpect(status().isBadRequest());
        mvc.perform(post(path).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(SALE_CHECKS, proof))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(post(path).with(user("staff").roles("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(withProof(SALE_CHECKS, proof))).andExpect(status().isConflict());
        mvc.perform(post(base + "/scan").with(user("staff").roles("EMPLOYEE"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        mvc.perform(post(base + "/simulate").with(user("staff").roles("EMPLOYEE"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("EMPLOYEE")))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/orders").with(user("owner").roles("CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/staff/orders").with(user("admin").roles("ADMIN")))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[0].items[0].qrToken").doesNotExist());
        assertThat(positionCount(id)).isEqualTo(1);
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
