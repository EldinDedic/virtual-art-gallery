package at.spengergasse.VAG_Diplomarbeit.repository.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.LoginSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

public interface LoginSessionRepository extends JpaRepository<LoginSession, UUID> {
    @Modifying
    @Query("""
            update LoginSession s set s.lastSeenAt =
                case when s.lastSeenAt < :now then :now else s.lastSeenAt end
            where s.id = :id and s.expiresAt > :now and s.lastSeenAt > :idleThreshold
              and s.user.id in (select u.id from User u where u.username = :username and u.unlocked)
            """)
    int touch(UUID id, String username, Instant now, Instant idleThreshold);

    @Modifying
    @Query("delete from LoginSession s where s.id = :id and s.user.id in (select u.id from User u where u.username = :username)")
    void deleteOwned(UUID id, String username);

    @Modifying
    @Query("delete from LoginSession s where s.user.id = :userId")
    void revokeAll(long userId);

    @Modifying
    @Query("delete from LoginSession s where s.expiresAt <= :now or s.lastSeenAt <= :idleThreshold")
    void deleteInactive(Instant now, Instant idleThreshold);
}
