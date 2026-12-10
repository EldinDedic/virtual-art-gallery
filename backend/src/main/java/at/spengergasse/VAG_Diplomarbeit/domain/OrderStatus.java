package at.spengergasse.VAG_Diplomarbeit.domain;

import java.util.Set;

public enum OrderStatus {
    PENDING,
    PAID,
    PROCESSION,
    SHIPPED,
    COMPLETED,
    CANCELLED,
    REFUNDED,
    REJECTED;

    public static final Set<OrderStatus> UNRETURNED_RENTAL_STATUSES = Set.of(PAID, PROCESSION, SHIPPED);
}
