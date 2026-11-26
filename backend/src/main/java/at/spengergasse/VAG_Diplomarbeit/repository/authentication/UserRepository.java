package at.spengergasse.VAG_Diplomarbeit.repository.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Set;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);

    Optional<User> findById(Long id);

    Optional<User> findByEmail(@Size(max = 256) String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findLockedByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.resetTokenHash = :hash")
    Optional<User> findLockedByResetTokenHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.activationTokenHash = :hash")
    Optional<User> findLockedByActivationTokenHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findLockedById(long id);

    void deleteByUsername(String username);

    @Query("""
                SELECT u 
                FROM User u 
                JOIN u.roles r 
                WHERE r = :role
            """)
    Page<User> findAllByRole(Role role, Pageable pageable);

    @Query("""
                SELECT COUNT(u) 
                FROM User u 
                JOIN u.roles r 
                WHERE r = :role
            """)
    Integer countByRole(Role role);

    Optional<User> getUserByRegistrationNumber(@Size(min = 10) String registrationNumber);
}
