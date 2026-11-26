package at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs;

import at.spengergasse.VAG_Diplomarbeit.domain.ArtistProfile;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.UpdateImageDto;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@AllArgsConstructor
@Data
@Builder
public class UpdateArtistDto {

    private Long id;

    private String firstname;

    private String lastname;

    private LocalDate birthdate;

    private String phoneNumber;

    private String bio;
    private ArtistProfile profile;

    private String companyName;

    private String studioName;

    @JsonProperty("updateImageDto")
    private UpdateImageDto updateImageDto;

}
