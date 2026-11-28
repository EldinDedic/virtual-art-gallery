package at.spengergasse.VAG_Diplomarbeit.repository;


import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface ImageRepository extends JpaRepository<ImageEntity,Long> {
    List<ImageEntity> findByArtwork_IdAndArtworkDetailImageTrueOrderByImageId(long artworkId);

    @Query("""
            select i.imageId from ImageEntity i
            where i.artwork.id = :artworkId and i.artworkDetailImage = true
            order by i.imageId
            """)
    List<Long> findArtworkDetailImageIds(long artworkId);

    @Query("""
            select i.imgPath from ImageEntity i where i.imageId = :id and (
                exists (select a.id from Artwork a where a.imageEntity = i)
                or exists (select a.id from Artwork a where a.galleryThumbnail = i)
                or exists (select a.artistId from Artist a where a.imageEntity = i)
                or (i.artworkDetailImage = true and i.artwork is not null and i.newsletter is null)
            )
            """)
    Optional<String> findGalleryImagePath(long id);
}
