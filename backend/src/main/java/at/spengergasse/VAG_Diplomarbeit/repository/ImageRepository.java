package at.spengergasse.VAG_Diplomarbeit.repository;


import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface ImageRepository extends JpaRepository<ImageEntity,Long> {
    @Query("""
            select i.imgPath from ImageEntity i where i.imageId = :id and (
                exists (select a.id from Artwork a where a.imageEntity = i)
                or exists (select a.artistId from Artist a where a.imageEntity = i)
            )
            """)
    Optional<String> findGalleryImagePath(long id);
}
