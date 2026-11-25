package at.spengergasse.VAG_Diplomarbeit.repository;



import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public interface ArtistRepository extends JpaRepository<Artist,Long> {
    @Query("select a from Artist a left join fetch a.imageEntity order by a.artistId")
    List<Artist> findGalleryArtists();
}
