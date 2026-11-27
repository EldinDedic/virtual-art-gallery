package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkRating;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkRatingSummary;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRatingRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ArtworkRatingService {
    private final ArtworkRepository artworks;
    private final ArtworkRatingRepository ratings;

    @Transactional(readOnly = true)
    public ArtworkRatingSummary summary(long artworkId, UUID visitorId) {
        return ratings.findSummary(artworkId, visitorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    public ArtworkRatingSummary rate(long artworkId, UUID visitorId, int stars) {
        if (stars < 1 || stars > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        // Serialize votes and deletion for the same artwork.
        var artwork = artworks.findLockedById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        ratings.findByArtworkAndVisitorId(artwork, visitorId).ifPresentOrElse(
                rating -> rating.setStars(stars),
                () -> ratings.save(new ArtworkRating(artwork, visitorId, stars)));
        return summary(artworkId, visitorId);
    }
}
