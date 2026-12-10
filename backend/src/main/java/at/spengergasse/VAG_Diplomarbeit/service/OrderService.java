package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.RentalDeposit;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.BlockedPeriod;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutResult;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.Item;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.LineView;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.OrderView;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.RentalCalendar;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.RentalQuote;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.StaffAction;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.TestOutcome;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository.Reservation;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OrderService {
    private static final Set<OrderStatus> RESERVED = Set.of(
            OrderStatus.PAID, OrderStatus.PROCESSION, OrderStatus.SHIPPED, OrderStatus.COMPLETED);
    private static final Set<OrderStatus> CONTINUABLE = Set.of(OrderStatus.PAID, OrderStatus.PROCESSION, OrderStatus.SHIPPED);
    private static final PageRequest RECENT_ORDERS = PageRequest.of(0, 50);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Europe/Vienna");

    private final CustomerRepository customers;
    private final ArtworkRepository artworks;
    private final OrderRepository orders;
    private final OrderPositionRepository positions;

    @Value("${vag.checkout.demo-enabled:false}")
    private boolean demoEnabled;

    @Value("${vag.checkout.max-rental-days:30}")
    private int maxRentalDays;

    @Transactional(readOnly = true)
    public void checkRentalAvailability(String username, long artworkId, LocalDate from, LocalDate through) {
        validateAvailability(findArtwork(artworkId), new Item(artworkId, OrderTyp.RENTING, from, through),
                LocalDate.now(BUSINESS_ZONE), rentalCustomerId(username));
    }

    @Transactional(readOnly = true)
    public RentalQuote rentalQuote(String username, long artworkId, LocalDate from, LocalDate through) {
        var artwork = findArtwork(artworkId);
        var period = validateAvailability(artwork, new Item(artworkId, OrderTyp.RENTING, from, through),
                LocalDate.now(BUSINESS_ZONE), rentalCustomerId(username));
        return quoteRental(artwork, period);
    }

    @Transactional(readOnly = true)
    public RentalCalendar rentalCalendar(String username, long artworkId) {
        long customerId = rentalCustomerId(username);
        var artwork = findArtwork(artworkId);
        var today = LocalDate.now(BUSINESS_ZONE);
        if (!offers(artwork, AvailabilityStatus.RENTING)) return new RentalCalendar(today, maxRentalDays, false, List.of(), List.of());
        var reservations = reservations(artworkId, today.minusDays(1));
        if (hasPurchase(reservations)) return new RentalCalendar(today, maxRentalDays, false, List.of(), List.of());
        var mondays = reservations.stream().filter(reservation -> canContinue(reservation, customerId))
                .map(reservation -> reservation.getRentThrough().plusDays(1))
                .filter(date -> date.getDayOfWeek() == DayOfWeek.MONDAY)
                .distinct().sorted().toList();
        return new RentalCalendar(today, maxRentalDays, true, blockedPeriods(reservations, customerId, true), mondays);
    }

    @Transactional
    public CheckoutResult checkout(String username, CheckoutRequest request) {
        if (!demoEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Demo-Checkout ist deaktiviert.");
        }

        var customer = customers.findLockedByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Kundenkonto erforderlich."));
        var previous = orders.findByCustomerIdAndCheckoutRequestId(customer.getId(), request.requestId());
        if (previous.isPresent()) {
            return new CheckoutResult(TestOutcome.APPROVED, view(previous.get()));
        }
        if (request.outcome() != TestOutcome.APPROVED) {
            return new CheckoutResult(request.outcome(), null);
        }

        if (request.items().stream().map(Item::artworkId).distinct().count() != request.items().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Jedes Werk darf nur einmal im Warenkorb sein.");
        }

        var today = LocalDate.now(BUSINESS_ZONE);
        var lines = new ArrayList<OrderPosition>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        // Every checkout locks artworks in the same order before checking reservations.
        var sortedItems = request.items().stream().sorted(Comparator.comparing(Item::artworkId)).toList();
        for (var item : sortedItems) {
            var artwork = artworks.findLockedById(item.artworkId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunstwerk nicht gefunden."));
            var period = validateAvailability(artwork, item, today, customer.getId());
            var rental = item.type() == OrderTyp.RENTING ? quoteRental(artwork, period) : null;
            var amount = rental == null ? price(artwork.getPrice()) : rental.total();
            boolean chargeDeposit = rental != null && rental.depositDue().signum() > 0;
            var deposit = chargeDeposit ? new RentalDeposit(customer, rental.depositDue()) : period.deposit();
            total = total.add(amount);
            lines.add(OrderPosition.builder()
                    .artwork(artwork)
                    .artworkTitle(artwork.getTitle())
                    .amount(amount)
                    .orderTyp(item.type())
                    .rentStartTime(item.rentFrom())
                    .rentEndTime(item.rentThrough())
                    .rentalDeposit(deposit)
                    .depositCharged(chargeDeposit)
                    .rentalContinuation(period.continuation())
                    .build());
        }
        if (total.compareTo(request.expectedTotal()) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Der Gesamtpreis hat sich geändert.");
        }

        var order = orders.save(OrderEntity.builder()
                .dateOfOrder(today)
                .customer(customer)
                .orderStatus(OrderStatus.PAID)
                .checkoutRequestId(request.requestId())
                .totalAmount(total)
                .orderPositionList(lines)
                .build());
        for (var line : lines) {
            line.setOrderEntity(order);
        }
        positions.saveAll(lines);
        return new CheckoutResult(TestOutcome.APPROVED, view(order));
    }

    private record RentalPeriod(long days, boolean continuation, RentalDeposit deposit) {}

    private RentalPeriod validateAvailability(Artwork artwork, Item item, LocalDate today, long customerId) {
        boolean buying = item.type() == OrderTyp.BUYING;
        var allowed = buying ? AvailabilityStatus.BUYING : AvailabilityStatus.RENTING;
        if (!offers(artwork, allowed)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Das Kunstwerk ist dafür nicht verfügbar.");
        }

        LocalDate from = item.rentFrom();
        LocalDate through = item.rentThrough();
        long days = 1;
        if (buying) {
            if (from != null || through != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ein Kauf enthält keine Mietdaten.");
            }
            from = today;
            through = LocalDate.of(9999, 12, 31);
        } else {
            if (from == null || through == null || from.isBefore(today) || through.isBefore(from)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Mietzeitraum ist ungültig.");
            }
            if (from.getDayOfWeek().getValue() > DayOfWeek.FRIDAY.getValue()
                    || through.getDayOfWeek() == DayOfWeek.SATURDAY
                    || (from.getDayOfWeek() == DayOfWeek.FRIDAY && through.isBefore(from.plusDays(2)))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Bei einem Start am Freitag endet die Leihe frühestens am Sonntag. Samstag ist als Mietende gesperrt.");
            }
            days = ChronoUnit.DAYS.between(from, through) + 1;
            if (days > maxRentalDays) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Mietzeitraum ist zu lang.");
            }
        }

        var reservations = reservations(artwork.getId(), buying ? from : from.minusDays(1));
        if (hasPurchase(reservations) || overlaps(blockedPeriods(reservations, customerId, !buying), from, through)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Das Kunstwerk ist in diesem Zeitraum reserviert.");
        }
        if (buying) return new RentalPeriod(days, false, null);

        var precedingDay = from.minusDays(1);
        var predecessor = reservations.stream().filter(reservation -> canContinue(reservation, customerId)
                && reservation.getRentThrough().equals(precedingDay)).findFirst();
        if (from.getDayOfWeek() == DayOfWeek.MONDAY && predecessor.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montag ist nur bei einer direkten Anschlussleihe möglich.");
        }
        var deposit = predecessor.map(Reservation::getDeposit).filter(held -> held.getCreditedOn() == null).orElse(null);
        return new RentalPeriod(days, predecessor.isPresent(), deposit);
    }

    private boolean canContinue(Reservation reservation, long customerId) {
        return reservation.getOrderType() == OrderTyp.RENTING && reservation.getCustomerId() == customerId
                && CONTINUABLE.contains(reservation.getOrderStatus());
    }

    private RentalQuote quoteRental(Artwork artwork, RentalPeriod period) {
        var rentalAmount = price(artwork.getRentPrice()).multiply(BigDecimal.valueOf(period.days()));
        var paidDeposit = period.deposit() == null ? null : period.deposit().getAmount();
        var depositDue = paidDeposit == null ? price(artwork.getPrice()) : BigDecimal.ZERO;
        return new RentalQuote(rentalAmount, depositDue, paidDeposit, rentalAmount.add(depositDue), period.continuation());
    }

    private BigDecimal price(double amount) {
        if (!Double.isFinite(amount) || amount < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Der Preis dieses Kunstwerks ist ungültig.");
        }
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
    }

    private Artwork findArtwork(long artworkId) {
        return artworks.findById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunstwerk nicht gefunden."));
    }

    private long rentalCustomerId(String username) {
        return customers.findByUserUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Kundenkonto erforderlich."))
                .getId();
    }

    private boolean offers(Artwork artwork, AvailabilityStatus availability) {
        return artwork.getAvailabilityStatus() == availability || artwork.getAvailabilityStatus() == AvailabilityStatus.BOTH;
    }

    private List<Reservation> reservations(long artworkId, LocalDate since) {
        return positions.findReservations(artworkId, RESERVED, OrderTyp.BUYING, since);
    }

    private boolean hasPurchase(List<Reservation> reservations) {
        return reservations.stream().anyMatch(reservation -> reservation.getOrderType() == OrderTyp.BUYING);
    }

    private List<BlockedPeriod> blockedPeriods(List<Reservation> reservations, long customerId, boolean reservePickupDay) {
        return reservations.stream()
                .filter(reservation -> reservation.getOrderType() == OrderTyp.RENTING)
                .map(reservation -> {
                    // A change of customer needs a pickup day whichever rental was booked first.
                    long gap = reservePickupDay && reservation.getCustomerId() != customerId ? 1 : 0;
                    return new BlockedPeriod(reservation.getRentFrom().minusDays(gap),
                            reservation.getRentThrough().plusDays(gap));
                })
                .toList();
    }

    private boolean overlaps(List<BlockedPeriod> periods, LocalDate from, LocalDate through) {
        return periods.stream().anyMatch(period -> !period.from().isAfter(through) && !period.through().isBefore(from));
    }

    @Transactional(readOnly = true)
    public java.util.List<OrderView> history(String username) {
        return orders.findByCustomerUserUsernameOrderByOrderIdDesc(username, RECENT_ORDERS)
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public java.util.List<OrderView> staffOrders() {
        return orders.findAllByOrderByOrderIdDesc(RECENT_ORDERS).stream().map(this::view).toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteOrdersForCustomer(long customerId, boolean confirmed) {
        if (!confirmed) {
            if (orders.existsByCustomerId(customerId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Die Löschung der zugehörigen Bestellungen muss bestätigt werden.");
            }
            return;
        }
        positions.deleteAllForCustomer(customerId);
        orders.deleteAllForCustomer(customerId);
    }

    @Transactional
    public OrderView updateStatus(long id, StaffAction action) {
        var customerId = orders.findCustomerIdByOrderId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bestellung nicht gefunden."));
        customers.findLockedById(customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kundenkonto nicht gefunden."));
        var order = orders.findLockedById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bestellung nicht gefunden."));
        var current = order.getOrderStatus();
        var target = switch (action) {
            case ACCEPT -> OrderStatus.PROCESSION;
            case REJECT -> OrderStatus.REJECTED;
            case CANCEL -> OrderStatus.CANCELLED;
            case SHIP -> OrderStatus.SHIPPED;
            case COMPLETE -> OrderStatus.COMPLETED;
        };
        if (current == target) {
            return view(order);
        }

        boolean onlyContinuations = !order.getOrderPositionList().isEmpty()
                && order.getOrderPositionList().stream().allMatch(OrderPosition::isRentalContinuation);
        boolean allowed = switch (action) {
            case ACCEPT -> current == OrderStatus.PAID;
            case REJECT, CANCEL -> current == OrderStatus.PAID || current == OrderStatus.PROCESSION;
            case SHIP -> current == OrderStatus.PROCESSION && !onlyContinuations;
            case COMPLETE -> current == OrderStatus.SHIPPED || (current == OrderStatus.PROCESSION && onlyContinuations);
        };
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dieser Statuswechsel ist nicht möglich.");
        }
        var today = LocalDate.now(BUSINESS_ZONE);
        if (action == StaffAction.COMPLETE && order.getOrderPositionList().stream()
                .anyMatch(line -> (line.getRentalDeposit() != null || line.isRentalContinuation())
                        && !today.isAfter(line.getRentEndTime()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Die Abholung kann erst nach dem Mietende abgeschlossen werden.");
        }
        order.setOrderStatus(target);
        if (action == StaffAction.COMPLETE || action == StaffAction.CANCEL || action == StaffAction.REJECT) {
            for (var line : order.getOrderPositionList()) {
                creditDepositIfFinished(line.getRentalDeposit(), today);
            }
        }
        return view(order);
    }

    private void creditDepositIfFinished(RentalDeposit deposit, LocalDate today) {
        if (deposit == null || deposit.getCreditedOn() != null) return;
        var lastRental = positions.findFirstByRentalDepositIdAndOrderEntityOrderStatusInOrderByRentEndTimeDesc(
                deposit.getId(), RESERVED);
        if (lastRental.isEmpty() || lastRental.get().getOrderEntity().getOrderStatus() == OrderStatus.COMPLETED) {
            deposit.credit(today);
        }
    }

    private OrderView view(OrderEntity order) {
        var lines = order.getOrderPositionList().stream()
                .map(line -> {
                    var deposit = line.getRentalDeposit();
                    return new LineView(line.getArtwork().getId(), line.getArtworkTitle(), line.getOrderTyp(),
                            line.getRentStartTime(), line.getRentEndTime(), line.getAmount(),
                            deposit == null ? null : deposit.getAmount(), line.isDepositCharged(),
                            deposit == null ? null : deposit.getCreditedOn(), line.isRentalContinuation());
                })
                .toList();
        return new OrderView(order.getOrderId(), order.getCustomer().getId(), order.getDateOfOrder(),
                order.getOrderStatus(), "SIMULATED", order.getTotalAmount(), lines);
    }
}
