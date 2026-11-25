package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.web.multipart.MultipartFile;
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class CreateImageDto {

    private MultipartFile image;

}
