package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.CreateTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import lombok.*;

import java.util.List;
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateArtworkDto {

    private String title;
    private String description="descr";
    private double price=10;
    private String creationDate;
    private double rentPrice=5;
    private String size="height x width";

    private Long artistId;

    private AvailabilityStatus availabilityStatus;

    //private List<CreateImageDto> imageDtoList;
    private CreateImageDto createImageDto;

    private CreateTechniqueDto createTechniqueDto;



    public CreateArtworkDto(String title, Long artistId) {
        this.title = title;
        this.artistId = artistId;

    }
}
