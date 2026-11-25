package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.CreateTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.persistence.Id;
import lombok.*;

import java.util.List;
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateArtworkDto {

    @NotBlank @Size(max = 255)
    private String title;
    @Builder.Default @Size(max = 255)
    private String description="descr";
    @Builder.Default @PositiveOrZero
    private double price=10;
    @Size(max = 255)
    private String creationDate;
    @Builder.Default @PositiveOrZero
    private double rentPrice=5;
    @Builder.Default @Size(max = 255)
    private String size="height x width";

    @NotNull @Positive
    private Long artistId;

    @NotNull
    private AvailabilityStatus availabilityStatus;

    //private List<CreateImageDto> imageDtoList;
    private CreateImageDto createImageDto;

    private CreateTechniqueDto createTechniqueDto;



    public CreateArtworkDto(String title, Long artistId) {
        this.title = title;
        this.artistId = artistId;

    }
}
