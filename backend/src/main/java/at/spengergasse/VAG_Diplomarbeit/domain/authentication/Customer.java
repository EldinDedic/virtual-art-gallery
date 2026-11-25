package at.spengergasse.VAG_Diplomarbeit.domain.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.*;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "customer")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "idgenerator")
    @SequenceGenerator(name = "idgenerator",
            initialValue = 1000,
            sequenceName = "customer_seq",
            allocationSize = 1)
    private Long id;

    @OneToOne(optional = false, cascade = {CascadeType.MERGE, CascadeType.PERSIST})
    @JoinColumn(name = "user_id", nullable = false, referencedColumnName = "id")
    private User user;

    @Size(max = 256)
    @Column(nullable = false)
    private String firstname;

    @Size(max = 256)
    @Column(nullable = false)
    private String lastname;

    @Past
    @JsonFormat(pattern="yyyy-MM-dd")
    private LocalDate birthdate;

    @Size(max = 20)
    @Column(name = "phone_number")
    private String phoneNumber;

    @ManyToOne(cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @JoinColumn(name = "address", foreignKey = @ForeignKey(name = "FK_customers_2_addresses"))
    private Address address;

    @OneToMany(mappedBy = "customer")
    private List<OrderEntity> orderList;
}
