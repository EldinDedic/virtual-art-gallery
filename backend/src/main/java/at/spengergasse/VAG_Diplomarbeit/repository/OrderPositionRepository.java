package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.RentalDeposit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface OrderPositionRepository extends JpaRepository<OrderPosition, Long> {
    String UNRETURNED_RENTAL = "p.orderTyp = :rental and p.orderEntity.orderStatus in :statuses and p.pickupReportedAt is null";

    boolean existsByArtworkId(long artworkId);

    @Query("""
            select p from OrderPosition p
            where p.artwork.id = :artworkId and p.orderEntity.customer.id = :customerId
              and p.orderTyp = :rental and p.orderEntity.orderStatus in :statuses
              and p.rentEndTime = :end
            """)
    Optional<OrderPosition> findPredecessor(long artworkId, long customerId, OrderTyp rental,
                                                       Set<OrderStatus> statuses, LocalDate end);

    @Query("""
            select p from OrderPosition p
            where p.artwork.id = :artworkId and p.orderEntity.customer.id = :customerId
              and p.rentalContinuation = true and p.orderEntity.orderStatus in :statuses
              and p.rentStartTime = :start
            """)
    Optional<OrderPosition> findSuccessor(long artworkId, long customerId, Set<OrderStatus> statuses, LocalDate start);

    @Query("""
            select p.orderEntity.customer.id as customerId,
                   p.rentStartTime as rentFrom, p.rentEndTime as rentThrough, deposit as deposit
            from OrderPosition p
            left join p.rentalDeposit deposit
            where p.artwork.id = :artworkId and
            """ + UNRETURNED_RENTAL)
    List<Reservation> findUnreturnedRentals(long artworkId, Set<OrderStatus> statuses, OrderTyp rental);

    @Query("select distinct p.artwork.id from OrderPosition p where " + UNRETURNED_RENTAL)
    List<Long> findRentedArtworkIds(Set<OrderStatus> statuses, OrderTyp rental);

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
            select max(p.rentEndTime) from OrderPosition p
            where p.artwork.id = :artworkId and p.orderEntity.customer.id = :customerId
              and p.rentalDeposit.id = :depositId and p.orderTyp = :rental
              and p.orderEntity.orderStatus in :statuses
            """)
    Optional<LocalDate> findLatestRentalEndForDeposit(long artworkId, long customerId, long depositId,
                                                       OrderTyp rental, Set<OrderStatus> statuses);

    @Query("""
            select p from OrderPosition p join fetch p.rentalDeposit d join fetch p.orderEntity o
            where o.customer.id = :customerId and p.pickupReportedAt is not null
              and d.refundInitiatedAt > :cutoff
            order by d.refundInitiatedAt desc, p.orderPositionId
            """)
    List<OrderPosition> findRecentDepositTransfers(long customerId, Instant cutoff);

    interface Reservation {
        long getCustomerId();
        LocalDate getRentFrom();
        LocalDate getRentThrough();
        RentalDeposit getDeposit();
    }
}
