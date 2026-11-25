package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class ResponseMaterialDto {

    private Long materialId;

    private String name;

}
