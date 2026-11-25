package at.spengergasse.VAG_Diplomarbeit.domain.authentication;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "employee")
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "idgenerator")
    @SequenceGenerator(name = "idgenerator",
            initialValue = 1000,
            sequenceName = "employee_seq",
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

    @Size(max = 20)
    @Column(name = "phone_number")
    private String phoneNumber;
}
