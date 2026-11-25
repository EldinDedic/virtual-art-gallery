package at.spengergasse.VAG_Diplomarbeit.domain.authentication;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "registered_user")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "idgenerator")
    @SequenceGenerator(name = "idgenerator",
            initialValue = 1000,
            sequenceName = "user_seq",
            allocationSize = 1)
    private Long id;

    @Size(max = 256)
    @Column(nullable = false, unique = true)
    private String email;

    @Size(max = 256)
    @Column(nullable = false)
    private String username;

    @JsonIgnore
    private String password;

    @Enumerated(EnumType.STRING)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles",
            joinColumns = @JoinColumn(foreignKey = @ForeignKey(name = "FK_user_2_roles")))
    private Set<Role> roles;

    private boolean unlocked;

    @Size(min = 10)
    @Column(name = "registration_number")
    private String registrationNumber;
}
