package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutResult;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.DepositNotice;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.HandoverRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.OrderView;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.RentalCalendar;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.RentalQuote;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.ReturnRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.ScanRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.ScanResult;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.SimulationRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.UpdateRequest;
import at.spengergasse.VAG_Diplomarbeit.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orders;

    @GetMapping("/api/orders/rental-availability/{artworkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rentalAvailability(Principal principal, @PathVariable long artworkId, @RequestParam LocalDate from,
                                   @RequestParam LocalDate through) {
        orders.checkRentalAvailability(principal.getName(), artworkId, from, through);
    }

    @GetMapping("/api/orders/rental-calendar/{artworkId}")
    public ResponseEntity<RentalCalendar> rentalCalendar(Principal principal, @PathVariable long artworkId,
                                                        @RequestParam(required = false) LocalDate monthStart,
                                                        @RequestParam(defaultValue = "false") boolean continuationOnly) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(orders.rentalCalendar(principal.getName(), artworkId, monthStart, continuationOnly));
    }

    @GetMapping("/api/orders/rental-quote/{artworkId}")
    public ResponseEntity<RentalQuote> rentalQuote(Principal principal, @PathVariable long artworkId,
                                                  @RequestParam LocalDate from, @RequestParam LocalDate through,
                                                  @RequestParam(defaultValue = "false") boolean continuationOnly) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(orders.rentalQuote(principal.getName(), artworkId, from, through, continuationOnly));
    }

    @PostMapping("/api/orders/checkout")
    public CheckoutResult checkout(Principal principal, @Valid @RequestBody CheckoutRequest request) {
        return orders.checkout(principal.getName(), request);
    }

    @GetMapping("/api/orders")
    public List<OrderView> history(Principal principal) {
        return orders.history(principal.getName());
    }

    @GetMapping("/api/orders/deposit-notices")
    public ResponseEntity<List<DepositNotice>> depositNotices(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(orders.depositNotices(principal.getName()));
    }

    @GetMapping("/api/staff/orders")
    public List<OrderView> staffOrders(Authentication auth) {
        return orders.staffOrders(isAdmin(auth));
    }

    private boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    @PatchMapping("/api/staff/orders/{id}")
    public OrderView updateOrder(Authentication auth, @PathVariable long id, @Valid @RequestBody UpdateRequest request) {
        return orders.updateStatus(id, request.action(), isAdmin(auth));
    }

    @PostMapping("/api/staff/orders/{id}/items/{artworkId}/scan")
    public ScanResult scan(Principal principal, @PathVariable long id, @PathVariable long artworkId,
                           @Valid @RequestBody ScanRequest request) {
        return orders.scan(id, artworkId, principal.getName(), request.purpose(), request.token());
    }

    @PostMapping("/api/staff/orders/{id}/items/{artworkId}/simulate")
    public ScanResult simulate(Principal principal, @PathVariable long id, @PathVariable long artworkId,
                               @Valid @RequestBody SimulationRequest request) {
        return orders.scan(id, artworkId, principal.getName(), request.purpose(), null);
    }

    @PostMapping("/api/staff/orders/{id}/items/{artworkId}/pickup")
    public OrderView reportPickup(Principal principal, @PathVariable long id, @PathVariable long artworkId, @Valid @RequestBody ReturnRequest request) {
        return orders.reportPickup(id, artworkId, principal.getName(), request);
    }

    @PostMapping("/api/staff/orders/{id}/items/{artworkId}/handover")
    public OrderView reportHandover(Principal principal, @PathVariable long id, @PathVariable long artworkId, @Valid @RequestBody HandoverRequest request) {
        return orders.reportHandover(id, artworkId, principal.getName(), request);
    }

    @PostMapping("/api/admin/orders/{id}/items/{artworkId}/damage-review")
    public OrderView reviewDamage(@PathVariable long id, @PathVariable long artworkId) {
        return orders.reviewDamage(id, artworkId);
    }

    @PostMapping("/api/admin/orders/{id}/items/{artworkId}/deposit-transfer")
    public OrderView recordDepositTransfer(@PathVariable long id, @PathVariable long artworkId) {
        return orders.recordDepositTransfer(id, artworkId);
    }
}
