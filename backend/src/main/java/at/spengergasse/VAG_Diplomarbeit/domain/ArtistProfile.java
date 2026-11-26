package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Embeddable
@Getter
@Setter
public class ArtistProfile {
    @Email
    @Size(max = 254)
    @Column(length = 254)
    private String email;

    @Size(max = 255)
    @Column(name = "birth_place")
    private String birthPlace;

    @PastOrPresent
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Column(name = "death_date")
    private LocalDate deathDate;

    @Size(max = 255)
    @Column(name = "death_place")
    private String deathPlace;

    @Size(max = 255)
    @Column(name = "main_residence")
    private String mainResidence;

    @Size(max = 255)
    private String nationality;

    @Size(max = 255)
    private String occupation;

    @Size(max = 255)
    @Column(name = "art_movement")
    private String artMovement;

    @Size(max = 2000)
    @Column(name = "art_style", length = 2000)
    private String artStyle;

    @Size(max = 2000)
    @Column(name = "preferred_subjects", length = 2000)
    private String preferredSubjects;

    @Size(max = 2000)
    @Column(name = "painting_techniques", length = 2000)
    private String paintingTechniques;

    @Size(max = 255)
    @Column(name = "active_period")
    private String activePeriod;

    @Column(name = "contact_public", nullable = false)
    private boolean contactPublic;
}
