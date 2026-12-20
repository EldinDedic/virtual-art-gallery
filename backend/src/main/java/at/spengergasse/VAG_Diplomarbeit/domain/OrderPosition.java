package at.spengergasse.VAG_Diplomarbeit.domain;




import at.spengergasse.VAG_Diplomarbeit.repository.converter.OrderTypConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "OrderPosition")
public class OrderPosition {

    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long orderPositionId;

    @Column(length = 2)
    private OrderTyp orderTyp;

    private LocalDate rentStartTime;
    private LocalDate rentEndTime;

    @Column(name = "artwork_title")
    private String artworkTitle;

    @Column(precision = 12, scale = 2)
    private BigDecimal amount;

    @ManyToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "rental_deposit_id")
    private RentalDeposit rentalDeposit;

    @Column(name = "deposit_charged", nullable = false)
    private boolean depositCharged;

    @Column(name = "rental_continuation", nullable = false)
    private boolean rentalContinuation;

    @Column(name = "pickup_reported_at")
    private Instant pickupReportedAt;

    @Column(name = "handed_over_at")
    private Instant handedOverAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_condition", length = 20)
    private ReturnCondition returnCondition;

    @Column(name = "return_notes", length = 1000)
    private String returnNotes;

    @Column(name = "damage_reviewed_at")
    private Instant damageReviewedAt;

    @ManyToOne
    @JoinColumn (name ="order_id")
    private OrderEntity orderEntity;

    @ManyToOne
    @JoinColumn (name ="artwork_id")
    private Artwork artwork;
}

