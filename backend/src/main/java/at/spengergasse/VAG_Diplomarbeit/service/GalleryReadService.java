package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ResponseArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO.ResponseMaterialDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository.GalleryArtwork;
import at.spengergasse.VAG_Diplomarbeit.repository.TechniqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GalleryReadService {
    private final ArtworkRepository artworks;
    private final ArtistRepository artists;
    private final TechniqueRepository techniques;

    public List<ResponseArtworkDto> artworks() {
        return artworkViews(artworks.findGalleryArtworks());
    }

    public List<ResponseArtworkDto> artistWorks(long artistId) {
        return artworkViews(artworks.findGalleryArtworksByArtist(artistId));
    }

    public List<ResponseArtistDto> artists() {
        return artists.findGalleryArtists().stream().map(this::artist).toList();
    }

    private List<ResponseArtworkDto> artworkViews(List<GalleryArtwork> rows) {
        var techniqueIds = rows.stream().map(GalleryArtwork::getTechniqueId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, List<ResponseMaterialDto>> materials = techniqueIds.isEmpty() ? Map.of()
                : techniques.findGalleryMaterials(techniqueIds).stream().collect(Collectors.groupingBy(
                        TechniqueRepository.GalleryMaterial::getTechniqueId,
                        Collectors.mapping(row -> new ResponseMaterialDto(row.getMaterialId(), row.getName()),
                                Collectors.toList())));
        return rows.stream().map(row -> artwork(row, materials)).toList();
    }

    private ResponseArtworkDto artwork(GalleryArtwork row, Map<Long, List<ResponseMaterialDto>> materials) {
        Long techniqueId = row.getTechniqueId();
        return ResponseArtworkDto.builder()
                .artworkId(row.getArtworkId())
                .title(row.getTitle())
                .description(row.getDescription())
                .price(row.getPrice())
                .rentPrice(row.getRentPrice())
                .size(row.getSize())
                .creationDate(row.getCreationDate())
                .availabilityStatus(row.getAvailabilityStatus())
                .artistId(row.getArtistId())
                .artistName(row.getArtistName())
                .responseTechniqueDto(techniqueId == null ? null : new ResponseTechniqueDto(
                        techniqueId, row.getTechniqueName(), row.getTechniqueDescription(),
                        materials.getOrDefault(techniqueId, List.of())))
                .imageDtoList(image(row.getImageId()))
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
                .imageUrl("/api/public/gallery-images/" + imageId)
                .thumbnailUrl("/api/public/gallery-images/" + imageId + "/thumbnail")
                .build();
    }
}
