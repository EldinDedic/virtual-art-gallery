package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateMaterialDto {

    //private Long materialId;

    private String name;
}
