package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "newsletter")
public class Newsletter {

    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long newsletterId;

    private String titel;


    private String description;

    @OneToMany (mappedBy = "newsletter")
    private List<ImageEntity> imageEntityList;
/*
    @ManyToMany
    @JoinTable(
            name = "newsletter_subscriber", // Name der Zwischentabelle
            joinColumns = @JoinColumn(name = "newsletter_id"), // Verknüpfung mit der Student-Tabelle
            inverseJoinColumns = @JoinColumn(name = "subscriber_id") // Verknüpfung mit der Course-Tabelle
    )
    private List<Subscriber> subscribers;*/
}
