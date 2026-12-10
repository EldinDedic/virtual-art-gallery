package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkDetails;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ArtistProfileDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ResponseArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO.ResponseMaterialDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto.BookingStatus;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRatingRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRatingRepository.GalleryRating;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository.GalleryArtwork;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.TechniqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GalleryReadService {
    private final ArtworkRepository artworks;
    private final ArtistRepository artists;
    private final TechniqueRepository techniques;
    private final ImageRepository images;
    private final ArtworkRatingRepository ratings;
    private final OrderPositionRepository orderPositions;

    public List<ResponseArtworkDto> artworks(Long artistId, UUID visitorId) {
        var rows = artistId == null ? artworks.findGalleryArtworks() : artworks.findGalleryArtworksByArtist(artistId);
        return artworkViews(rows, visitorId);
    }

    public Map<Long, BookingStatus> bookingStatuses() {
        var result = new HashMap<Long, BookingStatus>();
        orderPositions.findRentedArtworkIds(OrderStatus.UNRETURNED_RENTAL_STATUSES, OrderTyp.RENTING)
                .forEach(id -> result.put(id, BookingStatus.RENTED));
        artworks.findSoldArtworkIds().forEach(id -> result.put(id, BookingStatus.SOLD));
        return result;
    }

    public ArtworkDetails artworkDetails(long artworkId) {
        var artwork = artworks.findById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return artwork.getDetails() == null ? new ArtworkDetails() : artwork.getDetails();
    }

    public List<ResponseImageDto> artworkDetailImages(long artworkId) {
        if (!artworks.existsById(artworkId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return images.findArtworkDetailImageIds(artworkId).stream().map(this::image).toList();
    }

    public List<ResponseArtistDto> artists() {
        return artists.findGalleryArtists().stream().map(this::artist).toList();
    }

    public ArtistProfileDto artistProfile(long artistId) {
        return artistProfile(artistId, false);
    }

    public ArtistProfileDto adminArtistProfile(long artistId) {
        return artistProfile(artistId, true);
    }

    private ArtistProfileDto artistProfile(long artistId, boolean includePrivateContacts) {
        Artist artist = artists.findById(artistId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var profile = artist.getProfile();
        boolean includeContacts = includePrivateContacts || profile.isContactPublic();
        return new ArtistProfileDto(artist.getFirstname(), artist.getLastname(),
                includeContacts ? artist.getPhoneNumber() : null, includeContacts ? profile.getEmail() : null,
                artist.getBirthdate(), profile.getBirthPlace(), profile.getDeathDate(), profile.getDeathPlace(),
                profile.getMainResidence(), profile.getNationality(), profile.getOccupation(), profile.getArtMovement(),
                profile.getArtStyle(), profile.getPreferredSubjects(), profile.getPaintingTechniques(),
                profile.getActivePeriod(), artist.getBio());
    }

    private List<ResponseArtworkDto> artworkViews(List<GalleryArtwork> rows, UUID visitorId) {
        if (rows.isEmpty()) return List.of();

        var artworkIds = rows.stream().map(GalleryArtwork::getArtworkId).toList();
        var summaries = ratings.findGalleryRatings(artworkIds, visitorId).stream()
                .collect(Collectors.toMap(GalleryRating::getArtworkId, rating -> rating));
        var techniqueIds = rows.stream().map(GalleryArtwork::getTechniqueId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, List<ResponseMaterialDto>> materials = techniqueIds.isEmpty() ? Map.of()
                : techniques.findGalleryMaterials(techniqueIds).stream().collect(Collectors.groupingBy(
                        TechniqueRepository.GalleryMaterial::getTechniqueId,
                        Collectors.mapping(row -> new ResponseMaterialDto(row.getMaterialId(), row.getName()),
                                Collectors.toList())));
        var bookings = bookingStatuses();
        return rows.stream().map(row -> artwork(row, materials, summaries.get(row.getArtworkId()),
                bookings.getOrDefault(row.getArtworkId(), BookingStatus.AVAILABLE))).toList();
    }

    private ResponseArtworkDto artwork(GalleryArtwork row, Map<Long, List<ResponseMaterialDto>> materials,
                                       GalleryRating rating, BookingStatus bookingStatus) {
        Long techniqueId = row.getTechniqueId();
        return ResponseArtworkDto.builder()
                .artworkId(row.getArtworkId())
                .title(row.getTitle())
                .description(row.getDescription())
                .price(row.getPrice())
                .rentPrice(row.getRentPrice())
                .size(row.getSize())
                .ratingAverage(rating == null ? null : rating.getAverage())
                .ratingCount(rating == null ? 0 : rating.getVoteCount())
                .ownRatingStars(rating == null ? null : rating.getOwnStars())
                .creationDate(row.getCreationDate())
                .availabilityStatus(row.getAvailabilityStatus())
                .bookingStatus(bookingStatus)
                .artistId(row.getArtistId())
                .artistName(row.getArtistName())
                .artMovement(row.getArtMovement())
                .responseTechniqueDto(techniqueId == null ? null : new ResponseTechniqueDto(
                        techniqueId, row.getTechniqueName(), row.getTechniqueDescription(),
                        materials.getOrDefault(techniqueId, List.of())))
                .imageDtoList(image(row.getImageId()))
                .galleryThumbnailUrl(row.getGalleryThumbnailId() == null ? null
                        : galleryImageUrl(row.getGalleryThumbnailId()))
                .build();
    }

    private ResponseArtistDto artist(Artist artist) {
        return ResponseArtistDto.builder()
                .artistId(artist.getArtistId())
                .firstname(artist.getFirstname())
                .lastname(artist.getLastname())
                .bio(artist.getBio())
                .imageEntity(image(artist.getImageId()))
                .build();
    }

    private ResponseImageDto image(Long imageId) {
        if (imageId == null) return null;
        return ResponseImageDto.builder()
                .imageId(imageId)
                .imageUrl(galleryImageUrl(imageId))
                .thumbnailUrl(galleryImageUrl(imageId) + "/thumbnail")
                .build();
    }

    static String galleryImageUrl(long imageId) {
        return "/api/public/gallery-images/" + imageId;
    }
}
