package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO.ResponseMaterialDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class ResponseTechniqueDto {

    private Long id;

    private String name;

    private String techniqueDescription;

    private List<ResponseMaterialDto> responseMaterialDtos;
}
