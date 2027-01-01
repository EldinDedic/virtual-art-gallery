package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
    Optional<OrderEntity> findByCustomerIdAndCheckoutRequestId(long customerId, UUID requestId);

    @EntityGraph(attributePaths = {"customer", "orderPositionList.artwork", "orderPositionList.rentalDeposit"})
    List<OrderEntity> findByCustomerUserUsernameAndOrderStatusInOrderByOrderIdDesc(String username, Set<OrderStatus> statuses);

    @EntityGraph(attributePaths = {"customer", "orderPositionList.artwork", "orderPositionList.rentalDeposit"})
    List<OrderEntity> findAllByOrderByOrderIdDesc();

    @EntityGraph(attributePaths = {"customer", "orderPositionList.artwork", "orderPositionList.rentalDeposit"})
    List<OrderEntity> findByOrderStatusInOrderByOrderIdDesc(Set<OrderStatus> statuses);

    boolean existsByCustomerId(long customerId);

    @Query("select o.customer.id from OrderEntity o where o.orderId = :id")
    Optional<Long> findCustomerIdByOrderId(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrderEntity o where o.orderId = :id")
    Optional<OrderEntity> findLockedById(long id);
}
