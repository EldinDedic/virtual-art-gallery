package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.RentalDeposit;
import at.spengergasse.VAG_Diplomarbeit.domain.ReturnCondition;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.BlockedPeriod;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutResult;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.DepositNotice;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.HandoverRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.InspectionCheck;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.Item;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.LineView;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.OrderView;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.QrPurpose;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.RentalCalendar;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.RentalQuote;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.ReturnRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.ScanResult;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.StaffAction;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.TestOutcome;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository.Reservation;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.InspectionCheck.*;

@Service
@RequiredArgsConstructor
public class OrderService {
    private enum Audience { CUSTOMER, EMPLOYEE, ADMIN }

    private static final Set<OrderStatus> RESERVED = Set.of(
            OrderStatus.PAID, OrderStatus.PROCESSION, OrderStatus.SHIPPED, OrderStatus.COMPLETED);
    private static final Set<OrderStatus> OPEN = Set.of(OrderStatus.PENDING, OrderStatus.PAID, OrderStatus.PROCESSION, OrderStatus.SHIPPED);
    private static final Duration DEPOSIT_NOTICE_DURATION = Duration.ofDays(3);
    private static final Set<InspectionCheck> SALE_CHECKS = Set.of(IDENTITY, PAYMENT, ARTWORK, CONDITION, RELEASE);
    private static final Set<InspectionCheck> RENTAL_CHECKS = Set.of(IDENTITY, ORDER, PAYMENT, DEPOSIT, ARTWORK, CONDITION, RELEASE);
    private static final Set<InspectionCheck> RETURN_CHECKS = Set.of(IDENTITY, ORDER, ARTWORK, CONDITION, COMPARISON, DOCUMENTATION);
    private static final Set<ReturnCondition> DAMAGE_CONDITIONS = Set.of(ReturnCondition.MINOR_DAMAGE, ReturnCondition.MAJOR_DAMAGE);

    private final CustomerRepository customers;
    private final ArtworkRepository artworks;
    private final OrderRepository orders;
    private final OrderPositionRepository positions;
    private final Clock businessClock;
    private final OrderQrService qr;

    @Value("${vag.checkout.demo-enabled:false}")
    private boolean demoEnabled;

    @Value("${vag.checkout.max-rental-days:30}")
    private int maxRentalDays;

    @Transactional(readOnly = true)
    public void checkRentalAvailability(String username, long artworkId, LocalDate from, LocalDate through) {
        validateAvailability(findArtwork(artworkId), new Item(artworkId, OrderTyp.RENTING, from, through, false),
                LocalDate.now(businessClock), rentalCustomerId(username));
    }

    @Transactional(readOnly = true)
    public RentalQuote rentalQuote(String username, long artworkId, LocalDate from, LocalDate through, boolean continuationOnly) {
        var artwork = findArtwork(artworkId);
        var period = validateAvailability(artwork, new Item(artworkId, OrderTyp.RENTING, from, through, continuationOnly),
                LocalDate.now(businessClock), rentalCustomerId(username));
        return quoteRental(artwork, period);
    }

    @Transactional(readOnly = true)
    public RentalCalendar rentalCalendar(String username, long artworkId, LocalDate monthStart, boolean continuationOnly) {
        long customerId = rentalCustomerId(username);
        var artwork = findArtwork(artworkId);
        var today = LocalDate.now(businessClock);
        var month = (monthStart == null ? today : monthStart).withDayOfMonth(1);
        if (month.isBefore(today.withDayOfMonth(1)) || month.getYear() > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kalendermonat ist ungültig.");
        }
        var holidays = RentalLogistics.holidays(month.minusDays(1), month.plusMonths(1).plusDays(maxRentalDays));
        if (artwork.isSold() || !offers(artwork, AvailabilityStatus.RENTING)) {
            return new RentalCalendar(today, maxRentalDays, false, List.of(), List.of(), holidays, continuationOnly);
        }
        var reservations = unreturnedRentals(artworkId);
        var continuationStarts = reservations.stream().filter(reservation -> reservation.getCustomerId() == customerId)
                .map(reservation -> reservation.getRentThrough().plusDays(1))
                .filter(date -> isContinuationStart(date, today))
                .distinct().sorted().toList();
        boolean onlyContinuations = continuationOnly || !reservations.isEmpty();
        boolean rentable = !onlyContinuations || !continuationStarts.isEmpty();
        return new RentalCalendar(today, maxRentalDays, rentable,
                rentable ? blockedPeriods(reservations, customerId) : List.of(), continuationStarts, holidays, onlyContinuations);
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

        var today = LocalDate.now(businessClock);
        var lines = new ArrayList<OrderPosition>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        // Every checkout locks artworks in the same order before checking reservations.
        var sortedItems = request.items().stream().sorted(Comparator.comparing(Item::artworkId)).toList();
        for (var item : sortedItems) {
            var artwork = lockArtwork(item.artworkId());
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
        lines.stream().filter(line -> line.getOrderTyp() == OrderTyp.BUYING)
                .forEach(line -> line.getArtwork().setSold(true));
        return new CheckoutResult(TestOutcome.APPROVED, view(order));
    }

    private record RentalPeriod(long days, boolean continuation, RentalDeposit deposit,
                                LocalDate deliveryOn, LocalDate pickupOn) {}

    private RentalPeriod validateAvailability(Artwork artwork, Item item, LocalDate today, long customerId) {
        boolean buying = item.type() == OrderTyp.BUYING;
        var allowed = buying ? AvailabilityStatus.BUYING : AvailabilityStatus.RENTING;
        if (artwork.isSold() || !offers(artwork, allowed)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Das Kunstwerk ist dafür nicht verfügbar.");
        }

        LocalDate from = item.rentFrom();
        LocalDate through = item.rentThrough();
        long days = 1;
        if (buying) {
            if (from != null || through != null || item.continuationOnly()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ein Kauf enthält keine Mietdaten.");
            }
        } else {
            if (from == null || through == null || from.isBefore(today) || through.isBefore(from)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Mietzeitraum ist ungültig.");
            }
            var endDay = through.getDayOfWeek();
            if (from.getDayOfWeek().getValue() > DayOfWeek.FRIDAY.getValue()
                    || endDay == DayOfWeek.FRIDAY || endDay == DayOfWeek.SATURDAY) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Freitag und Samstag sind als Mietende gesperrt. Bei einem Start am Freitag endet die Leihe frühestens am Sonntag.");
            }
            days = ChronoUnit.DAYS.between(from, through) + 1;
            if (days > maxRentalDays) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Mietzeitraum ist zu lang.");
            }
            if (!RentalLogistics.isServiceDay(through.plusDays(1))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Wähle ein Mietende, auf das ein Rückgabetag folgt.");
            }
        }

        var reservations = unreturnedRentals(artwork.getId());
        if (buying) {
            if (!reservations.isEmpty()) throw artworkRented();
            return new RentalPeriod(days, false, null, null, null);
        }

        var precedingDay = from.minusDays(1);
        var predecessor = reservations.stream().filter(reservation -> reservation.getCustomerId() == customerId
                && reservation.getRentThrough().equals(precedingDay)).findFirst();
        if (predecessor.isEmpty() && (item.continuationOnly() || !reservations.isEmpty())) throw artworkRented();
        if (overlaps(blockedPeriods(reservations, customerId), from, through)) throw artworkRented();
        if (from.getDayOfWeek() == DayOfWeek.MONDAY && predecessor.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montag ist nur bei einer direkten Anschlussleihe möglich.");
        }
        if (predecessor.isEmpty() && (!precedingDay.isAfter(today) || !RentalLogistics.isServiceDay(precedingDay))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Für eine neue Leihe muss der Abholtag am Vortag des Mietbeginns frühestens morgen liegen.");
        }
        var deposit = predecessor.map(Reservation::getDeposit).filter(RentalDeposit::isHeld).orElse(null);
        return new RentalPeriod(days, predecessor.isPresent(), deposit,
                predecessor.isPresent() ? null : precedingDay, through.plusDays(1));
    }

    private boolean isContinuationStart(LocalDate date, LocalDate today) {
        return !date.isBefore(today) && date.getDayOfWeek().getValue() <= DayOfWeek.FRIDAY.getValue();
    }

    private ResponseStatusException artworkRented() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Das Werk ist derzeit nicht zur Buchung verfügbar.");
    }

    private RentalQuote quoteRental(Artwork artwork, RentalPeriod period) {
        var rentalAmount = price(artwork.getRentPrice()).multiply(BigDecimal.valueOf(period.days()));
        var paidDeposit = period.deposit() == null ? null : period.deposit().getAmount();
        var depositDue = paidDeposit == null ? price(artwork.getPrice()) : BigDecimal.ZERO;
        return new RentalQuote(rentalAmount, depositDue, paidDeposit, rentalAmount.add(depositDue),
                period.continuation(), period.deliveryOn(), period.pickupOn());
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

    private List<Reservation> unreturnedRentals(long artworkId) {
        return positions.findUnreturnedRentals(artworkId, OrderStatus.UNRETURNED_RENTAL_STATUSES, OrderTyp.RENTING);
    }

    private List<BlockedPeriod> blockedPeriods(List<Reservation> reservations, long customerId) {
        return reservations.stream()
                .map(reservation -> {
                    if (reservation.getCustomerId() != customerId) {
                        return new BlockedPeriod(RentalLogistics.deliveryDay(reservation.getRentFrom()),
                                RentalLogistics.pickupDay(reservation.getRentThrough()));
                    }
                    return new BlockedPeriod(reservation.getRentFrom(), reservation.getRentThrough());
                })
                .toList();
    }

    private boolean overlaps(List<BlockedPeriod> periods, LocalDate from, LocalDate through) {
        return periods.stream().anyMatch(period -> !period.from().isAfter(through) && !period.through().isBefore(from));
    }

    @Transactional(readOnly = true)
    public List<OrderView> history(String username) {
        return orders.findByCustomerUserUsernameAndOrderStatusInOrderByOrderIdDesc(username, OPEN)
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderView> staffOrders(boolean admin) {
        var visible = admin ? orders.findAllByOrderByOrderIdDesc() : orders.findByOrderStatusInOrderByOrderIdDesc(OPEN);
        return visible.stream().map(order -> view(order, admin ? Audience.ADMIN : Audience.EMPLOYEE)).toList();
    }

    @Transactional(readOnly = true)
    public List<DepositNotice> depositNotices(String username) {
        var cutoff = businessClock.instant().minus(DEPOSIT_NOTICE_DURATION);
        return positions.findRecentDepositTransfers(rentalCustomerId(username), cutoff).stream()
                .map(line -> new DepositNotice(line.getOrderEntity().getOrderId(), line.getArtwork().getId(), line.getArtworkTitle(),
                        line.getRentalDeposit().getAmount(),
                        line.getRentalDeposit().getRefundInitiatedAt().plus(DEPOSIT_NOTICE_DURATION)))
                .toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireNoOrderHistory(long customerId) {
        if (orders.existsByCustomerId(customerId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Konten mit Bestellungen bleiben erhalten.");
        }
    }

    @Transactional
    public OrderView updateStatus(long id, StaffAction action, boolean admin) {
        if (!admin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        // Die erfolgreiche Zahlung genügt als Annahme. Nur eine Stornierung bleibt manuell möglich.
        if (action != StaffAction.CANCEL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dieser Statuswechsel ist nicht möglich.");
        }
        var order = lockOrder(id);
        var current = order.getOrderStatus();
        if (!OPEN.contains(current)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bestellung bereits beendet.");
        }
        boolean allowed = (current == OrderStatus.PAID || current == OrderStatus.PROCESSION)
                && order.getOrderPositionList().stream().noneMatch(line -> line.getHandedOverAt() != null
                        || line.getPickupReportedAt() != null || (line.getOrderTyp() == OrderTyp.RENTING && hasFollowingRental(line)));
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dieser Statuswechsel ist nicht möglich.");
        }
        order.getOrderPositionList().stream()
                .sorted(Comparator.comparingLong(line -> line.getArtwork().getId()))
                .forEach(line -> {
                    var artwork = lockArtwork(line.getArtwork().getId());
                    if (line.getOrderTyp() == OrderTyp.BUYING) artwork.setSold(false);
                });
        order.setOrderStatus(OrderStatus.CANCELLED);
        return view(order, Audience.ADMIN);
    }

    @Transactional
    public ScanResult scan(long orderId, long artworkId, String employee, QrPurpose purpose, String token) {
        if (token == null && !qr.simulationAllowed()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var order = lockOrder(orderId);
        var line = orderLine(order, artworkId);
        var code = actionableCode(line, purpose);
        String proof = qr.verifyScan(code, token, employee, line.getOrderPositionId());
        var customer = order.getCustomer();
        return new ScanResult(proof, customer.getId(), customer.getUser().getUsername(), customer.getFirstname(), customer.getLastname(),
                customer.getBirthdate(), orderId, line.getArtworkTitle(), order.getTotalAmount(), "SIMULATED");
    }

    private OrderPosition orderLine(OrderEntity order, long artworkId) {
        return order.getOrderPositionList().stream()
                .filter(item -> item.getArtwork().getId() == artworkId).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bestellposition nicht gefunden."));
    }

    private QrPurpose handoverPurpose(OrderPosition line) {
        return line.getOrderTyp() == OrderTyp.RENTING ? QrPurpose.RENTAL_PICKUP : QrPurpose.SALE_PICKUP;
    }

    private boolean reportable(OrderPosition line, QrPurpose purpose) {
        if (purpose == QrPurpose.RENTAL_RETURN) {
            return line.getOrderTyp() == OrderTyp.RENTING && pickupReportable(line, pickupDay(line));
        }
        var delivery = line.getRentStartTime() == null ? null : RentalLogistics.deliveryDay(line.getRentStartTime());
        return purpose == handoverPurpose(line) && handoverReportable(line, delivery);
    }

    private String actionableCode(OrderPosition line, QrPurpose purpose) {
        // Die lokale Vorführung erlaubt nur den tatsächlich ausgestellten Code vorzeitig.
        if (!reportable(line, purpose) && !(qr.simulationAllowed() && purpose != null
                && purpose == customerPurpose(line, pickupDay(line)))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, purpose == QrPurpose.RENTAL_RETURN
                    ? "Für dieses Werk kann die Rückgabe noch nicht gemeldet werden."
                    : "Für dieses Werk kann die Abholung nicht bestätigt werden.");
        }
        return qr.token(purpose == QrPurpose.RENTAL_RETURN ? rentalOrigin(line) : line, purpose);
    }

    @Transactional
    public OrderView reportHandover(long orderId, long artworkId, String employee, HandoverRequest request) {
        var order = lockOrder(orderId);
        var line = orderLine(order, artworkId);
        requireChecks(request.checks(), line.getOrderTyp() == OrderTyp.RENTING ? RENTAL_CHECKS : SALE_CHECKS);
        lockArtwork(artworkId);
        qr.requireProof(actionableCode(line, handoverPurpose(line)), employee, line.getOrderPositionId(), request.proof());
        line.setHandedOverAt(businessClock.instant());
        advanceOrder(order);
        return view(order, Audience.EMPLOYEE);
    }

    private void advanceOrder(OrderEntity order) {
        if (order.getOrderStatus() == OrderStatus.COMPLETED) return;
        // Nach der ersten Teilübergabe ist die bezahlte Bestellung in Bearbeitung.
        if (order.getOrderStatus() == OrderStatus.PAID) order.setOrderStatus(OrderStatus.PROCESSION);
        if (order.getOrderStatus() != OrderStatus.SHIPPED && order.getOrderPositionList().stream()
                .anyMatch(item -> !item.isRentalContinuation() && item.getHandedOverAt() == null)) return;
        boolean outstanding = order.getOrderPositionList().stream()
                .anyMatch(item -> item.getOrderTyp() == OrderTyp.RENTING && !rentalReturned(item));
        order.setOrderStatus(outstanding ? OrderStatus.SHIPPED : OrderStatus.COMPLETED);
    }

    private boolean rentalReturned(OrderPosition item) {
        while (item.getPickupReportedAt() == null) {
            if (item.getRentEndTime() == null) return false;
            item = positions.findSuccessor(item.getArtwork().getId(), item.getOrderEntity().getCustomer().getId(),
                    RESERVED, item.getRentEndTime().plusDays(1)).orElse(null);
            if (item == null) return false;
        }
        return true;
    }

    private void requireChecks(Set<InspectionCheck> checks, Set<InspectionCheck> required) {
        if (!required.equals(checks)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bestätige zuerst alle Prüfpunkte.");
        }
    }

    @Transactional
    public OrderView reportPickup(long orderId, long artworkId, String employee, ReturnRequest request) {
        var order = lockOrder(orderId);
        var line = rentalLine(order, artworkId);
        requireChecks(request.checks(), RETURN_CHECKS);
        lockArtwork(artworkId);
        qr.requireProof(actionableCode(line, QrPurpose.RENTAL_RETURN), employee, line.getOrderPositionId(), request.proof());
        line.setPickupReportedAt(businessClock.instant());
        line.setReturnCondition(request.condition());
        line.setReturnNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().strip());
        advanceOrder(order);
        // An extension has no physical handover of its own. Close the preceding orders as well.
        while (line.isRentalContinuation()) {
            line = predecessor(line);
            advanceOrder(line.getOrderEntity());
        }
        return view(order, Audience.EMPLOYEE);
    }

    @Transactional
    public OrderView reviewDamage(long orderId, long artworkId) {
        var order = lockOrder(orderId);
        var line = rentalLine(order, artworkId);
        if (line.getReturnCondition() == null || !DAMAGE_CONDITIONS.contains(line.getReturnCondition())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für dieses Werk liegt kein gemeldeter Schaden vor.");
        }
        if (line.getDamageReviewedAt() == null) line.setDamageReviewedAt(businessClock.instant());
        return view(order, Audience.ADMIN);
    }

    @Transactional
    public OrderView recordDepositTransfer(long orderId, long artworkId) {
        var order = lockOrder(orderId);
        var line = rentalLine(order, artworkId);
        var deposit = line.getRentalDeposit();
        if (line.getPickupReportedAt() == null || deposit == null || deposit.getCreditedOn() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für dieses Werk liegt keine gemeldete Rückgabe mit offener Kaution vor.");
        }
        if (line.getReturnCondition() != null && DAMAGE_CONDITIONS.contains(line.getReturnCondition())
                && line.getDamageReviewedAt() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Prüfe zuerst den gemeldeten Schaden.");
        }
        deposit.recordRefundInitiation(businessClock.instant());
        return view(order, Audience.ADMIN);
    }

    private OrderEntity lockOrder(long id) {
        var customerId = orders.findCustomerIdByOrderId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bestellung nicht gefunden."));
        customers.findLockedById(customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kundenkonto nicht gefunden."));
        return orders.findLockedById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bestellung nicht gefunden."));
    }

    private Artwork lockArtwork(long artworkId) {
        return artworks.findLockedById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunstwerk nicht gefunden."));
    }

    private OrderPosition rentalLine(OrderEntity order, long artworkId) {
        return order.getOrderPositionList().stream()
                .filter(line -> line.getArtwork().getId() == artworkId && line.getOrderTyp() == OrderTyp.RENTING)
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mietposition nicht gefunden."));
    }

    private boolean hasFollowingRental(OrderPosition line) {
        var deposit = line.getRentalDeposit();
        var end = line.getRentEndTime();
        return end != null && positions.hasFollowingRental(line.getArtwork().getId(), line.getOrderEntity().getCustomer().getId(),
                OrderTyp.RENTING, RESERVED, end, end.plusDays(1), deposit == null ? null : deposit.getId());
    }

    private LocalDate pickupDay(OrderPosition line) {
        return line.getRentEndTime() == null || hasFollowingRental(line) ? null : RentalLogistics.pickupDay(line.getRentEndTime());
    }

    // Der sichtbare Rückgabetermin folgt der Leihkette. pickupDay bleibt der tatsächlichen Rückgabeposition vorbehalten.
    private LocalDate scheduledReturnDay(OrderPosition line, LocalDate pickup) {
        if (pickup != null || line.getRentEndTime() == null) return pickup;
        long artworkId = line.getArtwork().getId();
        long customerId = line.getOrderEntity().getCustomer().getId();
        var end = line.getRentEndTime();
        var deposit = line.getRentalDeposit();
        // Auch ältere Leihketten mit gemeinsam hinterlegter Kaution berücksichtigen.
        if (deposit != null) {
            var latestEnd = positions.findLatestRentalEndForDeposit(artworkId, customerId, deposit.getId(),
                    OrderTyp.RENTING, RESERVED).orElse(end);
            if (latestEnd.isAfter(end)) end = latestEnd;
        }
        // Für Leihen ohne gemeinsame Kaution die lückenlose Vorgängerkette berücksichtigen.
        while (true) {
            var next = positions.findSuccessor(artworkId, customerId, RESERVED, end.plusDays(1)).orElse(null);
            if (next == null || next.getRentEndTime() == null || !next.getRentEndTime().isAfter(end)) break;
            end = next.getRentEndTime();
        }
        return RentalLogistics.pickupDay(end);
    }

    private OrderPosition predecessor(OrderPosition line) {
        return positions.findPredecessor(line.getArtwork().getId(), line.getOrderEntity().getCustomer().getId(),
                OrderTyp.RENTING, RESERVED, line.getRentStartTime().minusDays(1))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Ursprüngliche Leihe fehlt."));
    }

    private OrderPosition rentalOrigin(OrderPosition line) {
        while (line.isRentalContinuation()) line = predecessor(line);
        return line;
    }

    private boolean collected(OrderPosition line) {
        var status = line.getOrderEntity().getOrderStatus();
        return line.getHandedOverAt() != null || status == OrderStatus.SHIPPED || status == OrderStatus.COMPLETED;
    }

    private boolean pickupReportable(OrderPosition line, LocalDate pickupOn) {
        var status = line.getOrderEntity().getOrderStatus();
        return OrderStatus.UNRETURNED_RENTAL_STATUSES.contains(status)
                && pickupOn != null && !LocalDate.now(businessClock).isBefore(pickupOn)
                && line.getPickupReportedAt() == null && collected(rentalOrigin(line));
    }

    private QrPurpose customerPurpose(OrderPosition line, LocalDate pickup) {
        var status = line.getOrderEntity().getOrderStatus();
        if (!OrderStatus.UNRETURNED_RENTAL_STATUSES.contains(status) || line.getPickupReportedAt() != null) return null;
        if (!line.isRentalContinuation() && !collected(line)) return handoverPurpose(line);
        return pickup != null && collected(rentalOrigin(line)) ? QrPurpose.RENTAL_RETURN : null;
    }

    private boolean handoverReportable(OrderPosition line, LocalDate delivery) {
        var status = line.getOrderEntity().getOrderStatus();
        return (status == OrderStatus.PAID || status == OrderStatus.PROCESSION)
                && !line.isRentalContinuation() && line.getHandedOverAt() == null
                && (line.getOrderTyp() == OrderTyp.BUYING
                    || (delivery != null && !LocalDate.now(businessClock).isBefore(delivery)));
    }

    private String thumbnail(Artwork artwork) {
        if (artwork.getGalleryThumbnail() != null) {
            return GalleryReadService.galleryImageUrl(artwork.getGalleryThumbnail().getImageId());
        }
        return artwork.getImageEntity() == null ? null
                : GalleryReadService.galleryImageUrl(artwork.getImageEntity().getImageId()) + "/thumbnail";
    }

    private OrderView view(OrderEntity order) {
        return view(order, Audience.CUSTOMER);
    }

    private OrderView view(OrderEntity order, Audience audience) {
        boolean staff = audience != Audience.CUSTOMER;
        boolean admin = audience == Audience.ADMIN;
        var lines = order.getOrderPositionList().stream()
                .map(line -> {
                    var deposit = line.getRentalDeposit();
                    boolean scheduled = line.getOrderTyp() == OrderTyp.RENTING && RESERVED.contains(order.getOrderStatus());
                    var delivery = scheduled && !line.isRentalContinuation() && line.getRentStartTime() != null
                            ? RentalLogistics.deliveryDay(line.getRentStartTime()) : null;
                    var pickup = scheduled ? pickupDay(line) : null;
                    var scheduledReturn = scheduled ? scheduledReturnDay(line, pickup) : null;
                    boolean continuationAvailable = pickup != null && line.getPickupReportedAt() == null
                            && !line.getArtwork().isSold() && offers(line.getArtwork(), AvailabilityStatus.RENTING)
                            && OrderStatus.UNRETURNED_RENTAL_STATUSES.contains(order.getOrderStatus())
                            && isContinuationStart(line.getRentEndTime().plusDays(1), LocalDate.now(businessClock));
                    var activePurpose = customerPurpose(line, pickup);
                    var purpose = staff ? null : activePurpose;
                    // Vor der Abholung zeigt auch die Anschlussleihe den Code der ursprünglichen Position.
                    if (!staff && purpose == null && line.isRentalContinuation()
                            && OrderStatus.UNRETURNED_RENTAL_STATUSES.contains(order.getOrderStatus())
                            && line.getPickupReportedAt() == null) {
                        var origin = rentalOrigin(line);
                        if (customerPurpose(origin, null) == QrPurpose.RENTAL_PICKUP) {
                            purpose = QrPurpose.RENTAL_PICKUP;
                        }
                    }
                    var token = purpose == null ? null : qr.token(
                            line.isRentalContinuation() ? rentalOrigin(line) : line, purpose);
                    return new LineView(line.getArtwork().getId(), line.getArtworkTitle(), line.getOrderTyp(),
                            line.getRentStartTime(), line.getRentEndTime(), line.getAmount(),
                            deposit == null ? null : deposit.getAmount(), line.isDepositCharged(),
                            deposit == null ? null : deposit.getCreditedOn(), line.isRentalContinuation(),
                            delivery, pickup, scheduledReturn, pickupReportable(line, pickup), line.getPickupReportedAt(),
                            deposit == null ? null : deposit.getRefundInitiatedAt(), continuationAvailable,
                            audience == Audience.EMPLOYEE && handoverReportable(line, delivery), staff ? line.getHandedOverAt() : null,
                            staff ? line.getReturnCondition() : null, staff ? line.getReturnNotes() : null,
                            staff ? line.getDamageReviewedAt() : null, purpose, token,
                            audience == Audience.EMPLOYEE && activePurpose != null && qr.simulationAllowed(),
                            staff ? thumbnail(line.getArtwork()) : null);
                })
                .toList();
        return new OrderView(order.getOrderId(), order.getCustomer().getId(), order.getDateOfOrder(),
                order.getOrderStatus(), "SIMULATED", order.getTotalAmount(), lines,
                admin ? order.getCustomer().getFirstname() : null, admin ? order.getCustomer().getLastname() : null,
                admin ? order.getCustomer().getUser().getUsername() : null);
    }
}
