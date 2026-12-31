package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.CreateTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class CreateArtworkDto {
    public static final int MAX_IMAGES = 5;
    private static final String POSITIVE_DIMENSION = "(?=[0-9,]*[1-9])[0-9]+(?:,[0-9]+)?";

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
    @NotBlank(message = "Bitte Höhe und Breite in Zentimetern angeben.")
    @Size(max = 255)
    @Pattern(regexp = POSITIVE_DIMENSION + " × " + POSITIVE_DIMENSION + " cm",
            message = "Höhe und Breite müssen positive Zahlen in Zentimetern sein.")
    private String size;

    public void setSize(String value) {
        size = value == null || value.length() > 255 ? value : value.strip()
                .replace('.', ',')
                .replaceAll("\\s*[xX×]\\s*", " × ")
                .replaceAll("(?i)\\s*cm$", " cm");
    }

    @NotNull @Positive
    private Long artistId;

    @NotNull
    private AvailabilityStatus availabilityStatus;

    @Valid
    private ArtworkDetails details;

    private CreateImageDto createImageDto;

    private MultipartFile galleryThumbnail;

    @Size(max = MAX_IMAGES)
    private List<MultipartFile> additionalImages;

    @Size(max = MAX_IMAGES)
    private List<@NotNull @Positive Long> removedImageIds;

    private CreateTechniqueDto createTechniqueDto;



    public CreateArtworkDto(String title, Long artistId) {
        this.title = title;
        this.artistId = artistId;

    }
}
