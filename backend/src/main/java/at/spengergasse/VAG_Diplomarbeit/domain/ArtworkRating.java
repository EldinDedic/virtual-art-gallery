package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.util.UUID;

@Entity
@Table(name = "artwork_rating", uniqueConstraints = @UniqueConstraint(
        name = "uq_artwork_rating_visitor", columnNames = {"artwork_id", "visitor_id"}))
@Check(constraints = "stars between 1 and 5")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArtworkRating {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "artwork_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Artwork artwork;

    @Column(name = "visitor_id", nullable = false)
    private UUID visitorId;

    @Column(nullable = false)
    @Setter
    private int stars;

    public ArtworkRating(Artwork artwork, UUID visitorId, int stars) {
        this.artwork = artwork;
        this.visitorId = visitorId;
        this.stars = stars;
    }
}
