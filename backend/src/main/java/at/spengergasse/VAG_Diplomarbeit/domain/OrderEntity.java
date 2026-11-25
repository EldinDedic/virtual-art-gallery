package at.spengergasse.VAG_Diplomarbeit.domain;


import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.repository.converter.OrderStatusConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "shopping_order")
public class OrderEntity {

    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long orderId;

    private LocalDate dateOfOrder;

    @Column(length = 2)
    private OrderStatus orderStatus;

    @ManyToOne
    @JoinColumn(name= "customer_id", foreignKey = @ForeignKey(name = "FK_customers_2_order_entities"))
    private Customer customer;

    @OneToMany(mappedBy = "orderEntity")
    private List<OrderPosition> orderPositionList;
}

