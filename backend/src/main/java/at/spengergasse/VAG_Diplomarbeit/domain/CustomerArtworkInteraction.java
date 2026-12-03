package at.spengergasse.VAG_Diplomarbeit.domain;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "customer_artwork_interaction", uniqueConstraints = @UniqueConstraint(
        name = "uq_customer_artwork_interaction", columnNames = {"customer_id", "artwork_id"}))
@Check(constraints = "stars between 1 and 5")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerArtworkInteraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "artwork_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Artwork artwork;

    @Setter
    private Integer stars;

    @Column(nullable = false)
    @Setter
    private boolean favorite;

    public CustomerArtworkInteraction(Customer customer, Artwork artwork) {
        this.customer = customer;
        this.artwork = artwork;
    }
}
