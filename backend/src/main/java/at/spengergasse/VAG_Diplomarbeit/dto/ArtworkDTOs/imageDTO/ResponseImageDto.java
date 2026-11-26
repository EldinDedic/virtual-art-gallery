package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class ResponseImageDto {

    private Long imageId;
    private byte[] image;
    private String imagePath;
    private String imageUrl;
    private String thumbnailUrl;

}
