package at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs;


import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ResponseArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.service.ArtistService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.query.FluentQuery;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class ResponseArtworkDto {
    public enum BookingStatus { AVAILABLE, RENTED, SOLD }

    private Long artworkId;
    private String title;
    private String description;
    private double price;
    private String creationDate;
    private double rentPrice;
    private String size;
    private Double ratingAverage;
    private Long ratingCount;
    private Integer ownRatingStars;

    private Long artistId;
    private String artistName;
    private String artMovement;

    private AvailabilityStatus availabilityStatus;
    private BookingStatus bookingStatus;
    //private ResponseImageDto imageDto;


    //private List<ResponseImageDto> imageDtoList;
    private ResponseImageDto imageDtoList;

    private String galleryThumbnailUrl;

    private ResponseTechniqueDto responseTechniqueDto;

    public String getArtistFullName(@Autowired ArtistService artistService) {
        try {
            ResponseArtistDto artistDto=artistService.getArtist(artistId);
            String fullName=artistDto.getFullName();
            return fullName;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
