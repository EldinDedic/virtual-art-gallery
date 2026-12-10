package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.RentalDeposit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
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
                   p.rentStartTime as rentFrom, p.rentEndTime as rentThrough,
                   p.orderEntity.orderStatus as orderStatus, deposit as deposit, p.pickupReportedAt as pickupReportedAt
            from OrderPosition p
            left join p.rentalDeposit deposit
            where p.artwork.id = :artworkId
              and p.orderEntity.orderStatus in :reservedStatuses
              and (p.orderTyp = :purchase or p.rentEndTime >= :since)
            """)
    List<Reservation> findReservations(long artworkId, Set<OrderStatus> reservedStatuses, OrderTyp purchase,
                                       LocalDate since);

    @Query("""
            select count(p) > 0 from OrderPosition p left join p.rentalDeposit d
            where p.artwork.id = :artworkId and p.orderEntity.customer.id = :customerId
              and p.orderTyp = :rental and p.orderEntity.orderStatus in :statuses
              and p.rentStartTime > :end
              and ((p.rentalContinuation = true and p.rentStartTime = :nextDay) or d.id = :depositId)
            """)
    boolean hasFollowingRental(long artworkId, long customerId, OrderTyp rental, Set<OrderStatus> statuses,
                               LocalDate end, LocalDate nextDay, Long depositId);

    @Query("""
            select p from OrderPosition p join fetch p.rentalDeposit d join fetch p.orderEntity o
            where o.customer.id = :customerId and p.pickupReportedAt is not null
              and d.refundInitiatedAt > :cutoff
            order by d.refundInitiatedAt desc, p.orderPositionId
            """)
    List<OrderPosition> findRecentDepositTransfers(long customerId, Instant cutoff);

    interface Reservation {
        OrderTyp getOrderType();
        long getCustomerId();
        LocalDate getRentFrom();
        LocalDate getRentThrough();
        OrderStatus getOrderStatus();
        RentalDeposit getDeposit();
        Instant getPickupReportedAt();
    }
}
