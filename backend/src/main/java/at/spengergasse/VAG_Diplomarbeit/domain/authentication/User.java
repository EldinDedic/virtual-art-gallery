package at.spengergasse.VAG_Diplomarbeit.domain.authentication;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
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

    @JsonIgnore
    @Column(name = "activation_token_hash", length = 64)
    private String activationTokenHash;

    @JsonIgnore
    @Column(name = "activation_expires_at")
    private Instant activationExpiresAt;

    @JsonIgnore
    @Column(name = "reset_token_hash", length = 64)
    private String resetTokenHash;

    @JsonIgnore
    @Column(name = "reset_requested_at")
    private Instant resetRequestedAt;

    @JsonIgnore
    @Column(name = "reset_expires_at")
    private Instant resetExpiresAt;

    @JsonIgnore
    @Column(name = "privacy_notice_version", length = 20)
    private String privacyNoticeVersion;

    @JsonIgnore
    @Column(name = "privacy_acknowledged_at")
    private Instant privacyAcknowledgedAt;

    @Size(min = 10)
    @Column(name = "registration_number")
    private String registrationNumber;
}
