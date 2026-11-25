package at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class ResponseNewsletterDto {

    private Long id;

    private String titel;

    private String description;

    private List<ResponseImageDto> responseImageDtos;
}
