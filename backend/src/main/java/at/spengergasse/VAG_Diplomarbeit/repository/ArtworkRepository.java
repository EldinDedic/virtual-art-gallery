package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ArtworkRepository extends JpaRepository<Artwork, Long> {
    interface GalleryArtwork {
        Long getArtworkId();
        String getTitle();
        String getDescription();
        double getPrice();
        double getRentPrice();
        String getSize();
        String getCreationDate();
        AvailabilityStatus getAvailabilityStatus();
        Long getArtistId();
        String getArtistName();
        String getArtMovement();
        Long getImageId();
        Long getGalleryThumbnailId();
        Long getTechniqueId();
        String getTechniqueName();
        String getTechniqueDescription();
    }

    String GALLERY_QUERY = """
            select a.id as artworkId, a.title as title, a.description as description,
                a.price as price, a.rentPrice as rentPrice, a.size as size, a.creationDate as creationDate,
                a.availabilityStatus as availabilityStatus, artist.artistId as artistId, image.imageId as imageId,
                thumbnail.imageId as galleryThumbnailId,
                trim(concat(concat(coalesce(artist.firstname, ''), ' '), coalesce(artist.lastname, ''))) as artistName,
                artist.profile.artMovement as artMovement,
                technique.techniqueId as techniqueId, technique.name as techniqueName,
                technique.techniqueDescription as techniqueDescription
            from Artwork a
            left join a.artist artist
            left join a.imageEntity image
            left join a.galleryThumbnail thumbnail
            left join a.technique technique
            """;

    @Query(GALLERY_QUERY + "order by a.id desc")
    List<GalleryArtwork> findGalleryArtworks();

    @Query(GALLERY_QUERY + "where artist.artistId = :artistId order by a.id desc")
    List<GalleryArtwork> findGalleryArtworksByArtist(long artistId);

    @Query("select a.id from Artwork a where a.artist.artistId = :artistId order by a.id")
    List<Long> findIdsByArtist(long artistId);

    @Query("select a.id from Artwork a where a.sold = true")
    List<Long> findSoldArtworkIds();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Artwork a where a.id = :id")
    Optional<Artwork> findLockedById(long id);
}
