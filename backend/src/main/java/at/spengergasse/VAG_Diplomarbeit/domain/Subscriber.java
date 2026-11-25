package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "newsletter_subscriber")
public class Subscriber {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String subscriberEmail;

    private LocalDate subscribedAt;

    private boolean isActive;
/*
    @ManyToMany (mappedBy = "subscribers")
    private List<Newsletter> newsletterList;*/
}
