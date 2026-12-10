package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
    Optional<OrderEntity> findByCustomerIdAndCheckoutRequestId(long customerId, UUID requestId);

    List<OrderEntity> findByCustomerUserUsernameOrderByOrderIdDesc(String username, Pageable page);

    List<OrderEntity> findAllByOrderByOrderIdDesc(Pageable page);

    @Query("""
            select distinct o from OrderEntity o join o.orderPositionList p join p.rentalDeposit d
            where p.pickupReportedAt is not null and d.creditedOn is null and d.refundInitiatedAt is null
            order by o.orderId desc
            """)
    List<OrderEntity> findWithPendingDepositTransfers();

    boolean existsByCustomerId(long customerId);

    @Modifying
    @Query("delete from OrderEntity o where o.customer.id = :customerId")
    void deleteAllForCustomer(long customerId);

    @Query("select o.customer.id from OrderEntity o where o.orderId = :id")
    Optional<Long> findCustomerIdByOrderId(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrderEntity o where o.orderId = :id")
    Optional<OrderEntity> findLockedById(long id);
}
