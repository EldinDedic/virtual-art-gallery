package at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateArtistDto {

    private Long artistId;

    private String firstname;

    private String lastname;

    private LocalDate birthdate;

    private String phoneNumber;

    private String bio;

    //private String companyName;

    //private String studioName;

    private CreateImageDto createImageDto;


}

