package at.spengergasse.VAG_Diplomarbeit.domain;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "rental_deposit")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RentalDeposit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Customer customer;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "credited_on")
    private LocalDate creditedOn;

    @Column(name = "refund_initiated_at")
    private Instant refundInitiatedAt;

    public RentalDeposit(Customer customer, BigDecimal amount) {
        this.customer = customer;
        this.amount = amount;
    }

    public boolean isHeld() {
        return creditedOn == null && refundInitiatedAt == null;
    }

    public void recordRefundInitiation(Instant initiatedAt) {
        if (isHeld()) refundInitiatedAt = initiatedAt;
    }
}
