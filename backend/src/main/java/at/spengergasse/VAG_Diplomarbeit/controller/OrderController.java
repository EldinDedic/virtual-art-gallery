package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutRequest;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.CheckoutResult;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.OrderView;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.UpdateRequest;
import at.spengergasse.VAG_Diplomarbeit.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orders;

    @PostMapping("/api/orders/checkout")
    public CheckoutResult checkout(Principal principal, @Valid @RequestBody CheckoutRequest request) {
        return orders.checkout(principal.getName(), request);
    }

    @GetMapping("/api/orders")
    public List<OrderView> history(Principal principal) {
        return orders.history(principal.getName());
    }

    @GetMapping("/api/staff/orders")
    public List<OrderView> staffOrders() {
        return orders.staffOrders();
    }

    @PatchMapping("/api/staff/orders/{id}")
    public OrderView updateOrder(@PathVariable long id, @Valid @RequestBody UpdateRequest request) {
        return orders.updateStatus(id, request.action());
    }
}
