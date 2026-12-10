package at.spengergasse.VAG_Diplomarbeit.repository.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long>, JpaSpecificationExecutor<Customer> {

    Optional<Customer> findById(Long id);

    Optional<Customer> findByUserId(Long userId);

    Optional<Customer> findByUserUsername(String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> findLockedById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.user.id = :userId")
    Optional<Customer> findLockedByUserId(long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.user.username = :username")
    Optional<Customer> findLockedByUsername(String username);

    void delete(Customer customer);
}
