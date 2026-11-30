package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkRating;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkRatingSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ArtworkRatingRepository extends JpaRepository<ArtworkRating, Long> {
    interface GalleryRating {
        Long getArtworkId();
        Double getAverage();
        long getVoteCount();
        Integer getOwnStars();
    }

    @Query("""
            select rating.artwork.id as artworkId, avg(rating.stars) as average, count(rating.id) as voteCount,
                   max(case when rating.visitorId = :visitorId then rating.stars else null end) as ownStars
            from ArtworkRating rating
            where rating.artwork.id in :artworkIds
            group by rating.artwork.id
            """)
    List<GalleryRating> findGalleryRatings(Collection<Long> artworkIds, UUID visitorId);

    Optional<ArtworkRating> findByArtworkAndVisitorId(Artwork artwork, UUID visitorId);

    @Query("""
            select new at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkRatingSummary(
                avg(rating.stars), count(rating.id),
                max(case when rating.visitorId = :visitorId then rating.stars else null end))
            from Artwork artwork
            left join ArtworkRating rating on rating.artwork = artwork
            where artwork.id = :artworkId
            group by artwork.id
            """)
    Optional<ArtworkRatingSummary> findSummary(long artworkId, UUID visitorId);
}
