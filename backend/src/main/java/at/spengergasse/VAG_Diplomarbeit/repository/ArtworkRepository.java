package at.spengergasse.VAG_Diplomarbeit.repository;



import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ArtworkRepository extends JpaRepository<Artwork,Long> {
}
