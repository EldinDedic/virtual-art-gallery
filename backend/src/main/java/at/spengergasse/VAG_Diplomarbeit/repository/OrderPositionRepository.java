package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public interface OrderPositionRepository extends JpaRepository<OrderPosition, Long> {
    boolean existsByArtworkId(long artworkId);

    @Modifying
    @Query("""
            delete from OrderPosition p
            where p.orderEntity.orderId in (
                select o.orderId from OrderEntity o where o.customer.id = :customerId
            )
            """)
    void deleteAllForCustomer(long customerId);

    @Query("""
            select p.orderTyp as orderType, p.orderEntity.customer.id as customerId,
                   p.rentStartTime as rentFrom, p.rentEndTime as rentThrough
            from OrderPosition p
            where p.artwork.id = :artworkId
              and p.orderEntity.orderStatus in :reservedStatuses
              and (p.orderTyp = :purchase or p.rentEndTime >= :since)
            """)
    List<Reservation> findReservations(long artworkId, Set<OrderStatus> reservedStatuses, OrderTyp purchase,
                                       LocalDate since);

    interface Reservation {
        OrderTyp getOrderType();
        long getCustomerId();
        LocalDate getRentFrom();
        LocalDate getRentThrough();
    }
}
