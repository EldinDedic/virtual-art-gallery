package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO.CreateMaterialDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateTechniqueDto {

    private String name;

    private String techniqueDescription;

    private List<CreateMaterialDto> createMaterialDtoList;
}
