package at.spengergasse.VAG_Diplomarbeit.repository.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {

    Optional<Employee> findById(Long id);

    void delete(Employee employee);

    Optional<Employee> findByUserId(Long userId);

    void deleteEmployeeByUserId(Long userId);
}
