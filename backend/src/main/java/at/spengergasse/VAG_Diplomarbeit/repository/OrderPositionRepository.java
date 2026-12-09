package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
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
            select count(p) from OrderPosition p
            where p.artwork.id = :artworkId
              and p.orderEntity.orderStatus in :reservedStatuses
              and (p.orderTyp = :purchase
                   or (p.rentStartTime <= :through and p.rentEndTime >= :from))
            """)
    long countConflicts(long artworkId, Set<OrderStatus> reservedStatuses, OrderTyp purchase,
                        LocalDate from, LocalDate through);
}
