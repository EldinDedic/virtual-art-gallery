package at.spengergasse.VAG_Diplomarbeit.repository.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long>, JpaSpecificationExecutor<Customer> {

    Optional<Customer> findById(Long id);

    Optional<Customer> findByUserId(Long userId);

    void delete(Customer customer);

    void deleteCustomerByUserId(Long userId);
}
