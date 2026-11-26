package at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs;

import java.time.LocalDate;

public record PublicArtistProfileDto(
        String firstname, String lastname, String phoneNumber, String email,
        LocalDate birthdate, String birthPlace, LocalDate deathDate, String deathPlace,
        String mainResidence, String nationality, String occupation, String artMovement,
        String artStyle, String preferredSubjects, String paintingTechniques,
        String activePeriod, String bio
) {}
