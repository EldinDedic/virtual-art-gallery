package at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs;

import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import lombok.*;


import java.time.LocalDate;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Setter
@Getter
@Builder
public class ResponseArtistDto {

    private Long artistId;
    private String firstname;
    private String lastname;
    private LocalDate birthdate;
    private String phoneNumber;
    private String bio;

    private ResponseImageDto imageEntity;



    public String getFullName() {
        return (java.util.Objects.toString(firstname, "") + " " + java.util.Objects.toString(lastname, "")).strip();
    }
}
