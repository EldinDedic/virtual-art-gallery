package at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs;

import at.spengergasse.VAG_Diplomarbeit.domain.ArtistProfile;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import com.fasterxml.jackson.annotation.JsonInclude;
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

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private ArtistProfile profile;

    private ResponseImageDto imageEntity;



    public String getFullName() {
        return (java.util.Objects.toString(firstname, "") + " " + java.util.Objects.toString(lastname, "")).strip();
    }
}
