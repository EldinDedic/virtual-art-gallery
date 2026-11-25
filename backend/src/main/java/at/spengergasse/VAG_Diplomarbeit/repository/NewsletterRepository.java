package at.spengergasse.VAG_Diplomarbeit.repository;


import at.spengergasse.VAG_Diplomarbeit.domain.Newsletter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NewsletterRepository extends JpaRepository<Newsletter,Long> {
}
