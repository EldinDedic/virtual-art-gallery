package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.CustomerArtworkInteraction;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkStatistics;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CustomerArtworkState;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.CustomerArtworkInteractionRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CustomerArtworkInteractionService {

    private final CustomerRepository customers;
    private final ArtworkRepository artworks;
    private final CustomerArtworkInteractionRepository interactions;

    @Transactional(readOnly = true)
    public List<CustomerArtworkState> customerStates(long userId) {
        return interactions.findCustomerStates(userId);
    }

    @Transactional(readOnly = true)
    public List<ArtworkStatistics> statistics() {
        return interactions.findArtworkStatistics();
    }

    @Transactional
    public void view(long userId, long artworkId) {
        findInteraction(userId, artworkId, true);
    }

    @Transactional
    public void rate(long userId, long artworkId, int stars) {
        if (stars < 1 || stars > 5) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        findInteraction(userId, artworkId, true).orElseThrow().setStars(stars);
    }

    @Transactional
    public void favorite(long userId, long artworkId, boolean favorite) {
        findInteraction(userId, artworkId, favorite).ifPresent(interaction -> interaction.setFavorite(favorite));
    }

    private Optional<CustomerArtworkInteraction> findInteraction(long userId, long artworkId, boolean recordView) {
        // Use the same lock order as checkout and serialize concurrent first interactions.
        var customer = customers.findLockedByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        var artwork = artworks.findLockedById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var existing = interactions.findByCustomerIdAndArtworkId(customer.getId(), artworkId);
        if (existing.isEmpty() && recordView) {
            return Optional.of(interactions.save(new CustomerArtworkInteraction(customer, artwork)));
        }
        return existing;
    }
}
