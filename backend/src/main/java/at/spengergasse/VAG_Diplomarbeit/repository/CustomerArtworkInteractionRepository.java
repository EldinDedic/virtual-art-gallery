package at.spengergasse.VAG_Diplomarbeit.repository;

import at.spengergasse.VAG_Diplomarbeit.domain.CustomerArtworkInteraction;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkStatistics;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CustomerArtworkState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CustomerArtworkInteractionRepository extends JpaRepository<CustomerArtworkInteraction, Long> {

    Optional<CustomerArtworkInteraction> findByCustomerIdAndArtworkId(long customerId, long artworkId);

    @Query("""
            select new at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CustomerArtworkState(
                interaction.artwork.id, interaction.stars, interaction.favorite)
            from CustomerArtworkInteraction interaction
            where interaction.customer.user.id = :userId
            """)
    List<CustomerArtworkState> findCustomerStates(long userId);

    @Query("""
            select new at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkStatistics(
                artwork.id, artwork.title, avg(interaction.stars), count(interaction.stars),
                sum(case when interaction.favorite = true then 1 else 0 end), count(interaction.id))
            from Artwork artwork
            left join CustomerArtworkInteraction interaction on interaction.artwork = artwork
            group by artwork.id, artwork.title
            order by artwork.title, artwork.id
            """)
    List<ArtworkStatistics> findArtworkStatistics();
}
