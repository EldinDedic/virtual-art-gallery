package at.spengergasse.VAG_Diplomarbeit.dto.order;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.ReturnCondition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class OrderDtos {
    private OrderDtos() {}

    public enum TestOutcome { APPROVED, DECLINED, CANCELLED }
    public enum StaffAction { ACCEPT, REJECT, CANCEL, SHIP, COMPLETE }
    public enum InspectionCheck { IDENTITY, ORDER, PAYMENT, DEPOSIT, ARTWORK, CONDITION, RELEASE, COMPARISON, DOCUMENTATION }

    public enum QrPurpose { SALE_PICKUP, RENTAL_PICKUP, RENTAL_RETURN }

    public record ScanRequest(@NotNull QrPurpose purpose, @NotEmpty @Size(max = 80) String token) {}
    public record SimulationRequest(@NotNull QrPurpose purpose) {}
    public record ScanResult(String proof, long customerId, String username, String firstname, String lastname, LocalDate birthdate,
                             long orderId, String title, BigDecimal total, String paymentStatus) {}

    public record HandoverRequest(@NotEmpty @Size(max = 80) String proof, @NotEmpty @Size(max = 9) Set<@NotNull InspectionCheck> checks) {}

    public record ReturnRequest(@NotEmpty @Size(max = 80) String proof, @NotEmpty @Size(max = 9) Set<@NotNull InspectionCheck> checks,
                                @NotNull ReturnCondition condition, @Size(max = 1000) String notes) {}

    public record Item(
            @NotNull @Positive Long artworkId,
            @NotNull OrderTyp type,
            LocalDate rentFrom,
            LocalDate rentThrough,
            boolean continuationOnly) {}

    public record CheckoutRequest(
            @NotNull UUID requestId,
            @NotEmpty @Size(max = 20) List<@NotNull @Valid Item> items,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal expectedTotal,
            @NotNull TestOutcome outcome) {}

    public record UpdateRequest(@NotNull StaffAction action) {}

    public record BlockedPeriod(LocalDate from, LocalDate through) {}

    public record RentalCalendar(LocalDate today, int maxDays, boolean rentable,
                                 List<BlockedPeriod> blockedPeriods, List<LocalDate> continuationStarts,
                                 List<LocalDate> holidays, boolean continuationOnly) {}

    public record RentalQuote(BigDecimal rentalAmount, BigDecimal depositDue, BigDecimal paidDeposit,
                              BigDecimal total, boolean continuation, LocalDate deliveryOn, LocalDate pickupOn) {}

    public record DepositNotice(long orderId, long artworkId, String artworkTitle, BigDecimal amount, Instant expiresAt) {}

    public record LineView(
            long artworkId,
            String title,
            OrderTyp type,
            LocalDate rentFrom,
            LocalDate rentThrough,
            BigDecimal amount,
            BigDecimal depositAmount,
            boolean depositCharged,
            LocalDate depositCreditedOn,
            boolean rentalContinuation,
            LocalDate deliveryOn,
            LocalDate pickupOn,
            LocalDate scheduledReturnOn,
            boolean pickupReportable,
            Instant pickupReportedAt,
            Instant refundInitiatedAt,
            boolean continuationAvailable,
            boolean handoverReportable,
            Instant handedOverAt,
            ReturnCondition returnCondition,
            String returnNotes,
            Instant damageReviewedAt,
            QrPurpose qrPurpose,
            String qrToken,
            boolean simulationAllowed,
            String thumbnailUrl) {}

    public record OrderView(
            long id,
            long customerId,
            LocalDate date,
            OrderStatus status,
            String paymentStatus,
            BigDecimal total,
            List<LineView> items,
            String customerFirstname,
            String customerLastname,
            String customerUsername) {}

    public record CheckoutResult(TestOutcome outcome, OrderView order) {}
}
