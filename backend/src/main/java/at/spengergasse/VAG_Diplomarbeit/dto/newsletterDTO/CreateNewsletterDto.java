package at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateNewsletterDto {

    @NotBlank @Size(max = 150)
    private String titel;

    @NotBlank @Size(max = 255)
    private String description;

    @Size(max = 5)
    private List<CreateImageDto> imageDtoList;
}
