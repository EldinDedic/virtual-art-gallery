package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "customer_wall")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerWall {
    @Id
    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "height_cm", nullable = false, precision = 14, scale = 6)
    private BigDecimal heightCm;

    @Column(name = "width_cm", nullable = false, precision = 14, scale = 6)
    private BigDecimal widthCm;

    @Column(name = "image_key", nullable = false, unique = true)
    private UUID imageKey;

    public CustomerWall(long customerId) {
        this.customerId = customerId;
    }

    public void update(BigDecimal heightCm, BigDecimal widthCm, UUID imageKey) {
        this.heightCm = heightCm;
        this.widthCm = widthCm;
        this.imageKey = imageKey;
    }
}
