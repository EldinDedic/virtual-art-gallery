package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@AllArgsConstructor
@Data
@Builder
public class UpdateImageDto {

    private Long imageId;
    private MultipartFile image;
}
