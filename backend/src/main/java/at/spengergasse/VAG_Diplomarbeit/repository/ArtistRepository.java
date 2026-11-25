package at.spengergasse.VAG_Diplomarbeit.repository;



import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ArtistRepository extends JpaRepository<Artist,Long> {
}
