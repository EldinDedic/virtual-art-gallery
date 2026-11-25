package at.spengergasse.VAG_Diplomarbeit.repository;


import at.spengergasse.VAG_Diplomarbeit.domain.Subscriber;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SubscriberRepository extends JpaRepository<Subscriber,Long> {
    boolean existsBySubscriberEmailIgnoreCase(String email);
}
