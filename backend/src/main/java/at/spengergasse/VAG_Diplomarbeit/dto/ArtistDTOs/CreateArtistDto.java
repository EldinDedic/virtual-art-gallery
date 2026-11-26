package at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs;


import at.spengergasse.VAG_Diplomarbeit.domain.ArtistProfile;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Past;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateArtistDto {

    private Long artistId;

    @Size(max = 255)
    private String firstname;

    @NotBlank @Size(max = 255)
    private String lastname;

    @Past
    private LocalDate birthdate;

    @Size(max = 255)
    private String phoneNumber;

    @Size(max = 255)
    private String bio;

    @Valid
    private ArtistProfile profile;

    //private String companyName;

    //private String studioName;

    private CreateImageDto createImageDto;


}
