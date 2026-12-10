package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.RentalDeposit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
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
                   p.rentStartTime as rentFrom, p.rentEndTime as rentThrough,
                   p.orderEntity.orderStatus as orderStatus, deposit as deposit
            from OrderPosition p
            left join p.rentalDeposit deposit
            where p.artwork.id = :artworkId
              and p.orderEntity.orderStatus in :reservedStatuses
              and (p.orderTyp = :purchase or p.rentEndTime >= :since)
            """)
    List<Reservation> findReservations(long artworkId, Set<OrderStatus> reservedStatuses, OrderTyp purchase,
                                       LocalDate since);

    Optional<OrderPosition> findFirstByRentalDepositIdAndOrderEntityOrderStatusInOrderByRentEndTimeDesc(
            long depositId, Set<OrderStatus> statuses);

    interface Reservation {
        OrderTyp getOrderType();
        long getCustomerId();
        LocalDate getRentFrom();
        LocalDate getRentThrough();
        OrderStatus getOrderStatus();
        RentalDeposit getDeposit();
    }
}
