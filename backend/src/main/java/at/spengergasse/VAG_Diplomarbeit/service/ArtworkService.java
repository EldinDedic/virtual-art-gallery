package at.spengergasse.VAG_Diplomarbeit.service;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CreateArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ArtworkImageEditorDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkDetails;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository;
import at.spengergasse.VAG_Diplomarbeit.security.AuthenticationConstants;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@lombok.RequiredArgsConstructor
public class ArtworkService {

    private final ArtworkRepository artworkRepository;
    private final ArtistRepository artistRepository;
    private final ImageRepository imageRepository;
    private final OrderPositionRepository orderPositions;
    private final ImageService imageService;
    private final TechniqueService techniqueService;

    private final MailService mailService;
    @org.springframework.beans.factory.annotation.Value("${mim.default.image}") private String defaultImage;

    @Transactional(rollbackFor = IOException.class)
    public ResponseArtworkDto createArtwork(CreateArtworkDto createArtworkDto) throws IOException {
        Artwork artwork = Artwork.builder()
                .title(createArtworkDto.getTitle())
                .description(createArtworkDto.getDescription())
                .price(createArtworkDto.getPrice())
                .creationDate(createArtworkDto.getCreationDate())
                .rentPrice(createArtworkDto.getRentPrice())
                .size(createArtworkDto.getSize())
                .artist(HelpMethods.getEntityFromOptional(artistRepository.findById(createArtworkDto.getArtistId())))
                .availabilityStatus(createArtworkDto.getAvailabilityStatus())
                .build();

        updateArtworkDetails(artwork, createArtworkDto.getDetails());
        artwork = artworkRepository.save(artwork);
        updateArtworkImages(artwork, createArtworkDto);
        if (createArtworkDto.getCreateTechniqueDto() != null) {
            ResponseTechniqueDto responseTechniqueDto = techniqueService.saveNewTechnique(createArtworkDto.getCreateTechniqueDto());
            artwork.setTechnique(techniqueService.fromTechDtoToEntity(responseTechniqueDto));
        }
        artworkRepository.save(artwork);
        return getArtworkWithImages(artwork.getId());
    }

    @Transactional(readOnly = true)
    public ArtworkDetails detailsForEditing(long artworkId) {
        var artwork = artworkRepository.findById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return artwork.getDetails() == null ? new ArtworkDetails() : artwork.getDetails();
    }

    public void updateArtworkDetails(Artwork artwork, ArtworkDetails details) {
        if (details == null) return;
        requireAdmin("Nur Admins dürfen zusätzliche Werkdaten speichern.");
        artwork.setDetails(details);
    }

    @Transactional(readOnly = true)
    public List<ArtworkImageEditorDto> imagesForEditing(long artworkId) {
        var artwork = artworkRepository.findById(artworkId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return storedImages(artwork).stream().map(image -> new ArtworkImageEditorDto(
                image.getImageId(), image.getOriginalFilename(),
                "/api/public/gallery-images/" + image.getImageId() + "/thumbnail",
                !image.isArtworkDetailImage())).toList();
    }

    private List<ImageEntity> storedImages(Artwork artwork) {
        var main = artwork.getImageEntity();
        List<ImageEntity> result = new ArrayList<>();
        if (main != null && !imageService.isPlaceholderImage(main.getImgPath())) {
            result.add(main);
        }
        result.addAll(imageRepository.findByArtwork_IdAndArtworkDetailImageTrueOrderByImageId(artwork.getId()));
        return result;
    }

    public void updateArtworkImages(Artwork artwork, CreateArtworkDto dto) throws IOException {
        updateGalleryThumbnail(artwork, dto.getGalleryThumbnail());
        var previousMain = artwork.getImageEntity();
        List<MultipartFile> uploads = new ArrayList<>();
        if (dto.getCreateImageDto() != null && dto.getCreateImageDto().getImage() != null) {
            uploads.add(dto.getCreateImageDto().getImage());
        }
        if (dto.getAdditionalImages() != null) uploads.addAll(dto.getAdditionalImages());
        Set<Long> removals = dto.getRemovedImageIds() == null ? Set.of() : new HashSet<>(dto.getRemovedImageIds());
        if (previousMain != null && uploads.isEmpty() && removals.isEmpty()) return;

        var stored = storedImages(artwork);
        var removed = stored.stream().filter(image -> removals.contains(image.getImageId())).toList();
        if (removed.size() != removals.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Die zum Löschen markierten Bilder gehören nicht zu diesem Werk.");
        }
        var retained = new ArrayList<>(stored);
        retained.removeAll(removed);
        if (retained.size() + uploads.size() > CreateArtworkDto.MAX_IMAGES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pro Werk sind höchstens fünf Bilder möglich.");
        }

        for (MultipartFile file : uploads) {
            retained.add(imageService.saveArtworkUpload(file, artwork));
        }
        boolean hasPlaceholder = previousMain != null && imageService.isPlaceholderImage(previousMain.getImgPath());
        if (!retained.isEmpty()) {
            var main = retained.getFirst();
            main.setArtworkDetailImage(false);
            artwork.setImageEntity(main);
            if (hasPlaceholder) imageRepository.delete(previousMain);
        } else if (!hasPlaceholder) {
            String path = java.nio.file.Paths.get(defaultImage).toAbsolutePath().normalize().toString();
            artwork.setImageEntity(imageService.saveNewImagePathForArtwork(path, artwork));
        }

        for (var image : removed) {
            imageService.deleteStoredFileAfterCommit(image.getImgPath());
            imageRepository.delete(image);
        }
    }

    private void updateGalleryThumbnail(Artwork artwork, MultipartFile file) throws IOException {
        if (file == null) return;
        requireAdmin("Nur Admins dürfen Galeriebilder hochladen.");
        var previous = artwork.getGalleryThumbnail();
        artwork.setGalleryThumbnail(imageService.saveGalleryThumbnail(file));
        if (previous != null) {
            imageService.deleteStoredFileAfterCommit(previous.getImgPath());
            imageRepository.delete(previous);
        }
    }

    private void requireAdmin(String message) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities().stream()
                .noneMatch(authority -> AuthenticationConstants.ROLE_ADMIN.equals(authority.getAuthority()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
        }
    }

    public ResponseArtworkDto getArtworkWithImages(Long artworkId) {
        Artwork artworkEntity = HelpMethods.getEntityFromOptional(artworkRepository.findById(artworkId));

        // Konvertiere ArtworkEntity zu ResponseArtworkDto
        ResponseArtworkDto responseArtworkDto = fromEntityToDTO(artworkEntity);
        return responseArtworkDto;
    }

    private Artwork fromDTOToEnity(CreateArtworkDto createArtworkDto) throws IOException {

        String defaultImagePath = "/path/to/default/image.jpg";

        Artwork artwork =Artwork.builder()
                .title(createArtworkDto.getTitle())
                .description(createArtworkDto.getDescription())
                .price(createArtworkDto.getPrice())
                //.creationDate(HelpMethods.convertToDate(createArtworkDto.getCreationDate()))
                .creationDate((createArtworkDto.getCreationDate()))
                .rentPrice(createArtworkDto.getRentPrice())
                .size(createArtworkDto.getSize())
                .artist(HelpMethods.getEntityFromOptional(artistRepository.findById(createArtworkDto.getArtistId())))
                .availabilityStatus(createArtworkDto.getAvailabilityStatus())

                .build();


        ResponseImageDto responseImageDto=ResponseImageDto.builder()
                .imageId(artwork.getImageEntity().getImageId())
                .image(imageService.takeImage(artwork.getImageEntity().getImageId()))
                .build();

//        List<ImageEntity> imageEntities = new ArrayList<>();
//        if (createArtworkDto.getImageDtoList() != null && !createArtworkDto.getImageDtoList().isEmpty()) {
//            for (CreateImageDto imageDto : createArtworkDto.getImageDtoList()) {
//                String imagePath;
//                if (imageDto.getImage() != null && !imageDto.getImage().isEmpty()) {
//                    imagePath = imageService.saveFile(imageDto.getImage(), "artwork");
//                } else {
//                    imagePath = defaultImagePath;
//                }
//
//                ImageEntity imageEntity = imageService.saveNewImagePathForArtwork(imagePath, artwork);
//                //imageEntity.setArtwork(artwork);
//                imageEntities.add(imageEntity);
//            }
//        }
//        artwork.setImageEntityList(imageEntities);
            return artwork;

    }
    private ResponseArtworkDto fromEntityToDTO(Artwork artworkEntity){
        ResponseArtworkDto responseArtworkDto = ResponseArtworkDto.builder()
                .artworkId(artworkEntity.getId())
                .title(artworkEntity.getTitle())
                .description(artworkEntity.getDescription())
                .price(artworkEntity.getPrice())
                .creationDate(artworkEntity.getCreationDate())
                .rentPrice(artworkEntity.getRentPrice())
                .size(artworkEntity.getSize())
                .artistId(artworkEntity.getArtist().getArtistId())
                .availabilityStatus(artworkEntity.getAvailabilityStatus())
                .galleryThumbnailUrl(artworkEntity.getGalleryThumbnail() == null ? null
                        : GalleryReadService.galleryImageUrl(artworkEntity.getGalleryThumbnail().getImageId()))
                .build();


        /*List<ResponseImageDto> imageDtoList = artworkEntity.getImageEntityList().stream()
                .map(imageEntity -> {
                    try {
                        return ResponseImageDto.builder()
                                .imageId(imageEntity.getImageId())
                                .image(imageService.takeImage(imageEntity.getImageId()))
                                .build();
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                })
                .collect(Collectors.toList());

        responseArtworkDto.setImageDtoList(imageDtoList);*/


        try{
                responseArtworkDto.setImageDtoList(ResponseImageDto.builder()
                        .imageId(artworkEntity.getImageEntity().getImageId())
                        .image(imageService.takeImage(artworkEntity.getImageEntity().getImageId()))
                        .imagePath(imageService.getPathImage(artworkEntity.getImageEntity().getImageId()))
                        .build());
        } catch (Exception e){
            e.printStackTrace();
        }


        if (artworkEntity.getTechnique()!=null) {
            responseArtworkDto.setResponseTechniqueDto(techniqueService.fromTechnEntityTODTO(artworkEntity.getTechnique()));
        }
        return responseArtworkDto;
    }

    public List<ResponseArtworkDto> getAllArtworkWithImages() {

        List<Artwork> artworks = artworkRepository.findAll();
        List<ResponseArtworkDto> responseArtworkDtos=new ArrayList<>();
        for (Artwork artwork : artworks){
            responseArtworkDtos.add(getArtworkWithImages(artwork.getId()));
        }
        return responseArtworkDtos;
    }

    public List<ResponseImageDto> getArtworkImagesByArtist(Long artistId) {
        List<Artwork> artworks = artworkRepository.findAll();
        List<ResponseImageDto> responseArtworkDtos=new ArrayList<>();
        for (Artwork artwork : artworks){
            if(java.util.Objects.equals(artwork.getArtist().getArtistId(), artistId)){
                responseArtworkDtos.add(getArtworkWithImages(artwork.getId()).getImageDtoList());
            }
        }
        return responseArtworkDtos;
    }


    public List<ResponseArtworkDto> getArtworksByArtist(Long artistId) {
        List<Artwork> artworks = artworkRepository.findAll();
        List<ResponseArtworkDto> responseArtworkDtos=new ArrayList<>();
        for (Artwork artwork : artworks){
            if(java.util.Objects.equals(artwork.getArtist().getArtistId(), artistId)){
                responseArtworkDtos.add(getArtworkWithImages(artwork.getId()));
            }
        }
        return responseArtworkDtos;
    }

    public Set<ResponseImageDto> getArtworkImagesSetByArtist(Long artistId) {
        Set<Artwork> artworks = new HashSet<>(artworkRepository.findAll());
        Set<ResponseImageDto> responseArtworkDtos = new HashSet<>();
        for (Artwork artwork : artworks){
            if(java.util.Objects.equals(artwork.getArtist().getArtistId(), artistId)){
                responseArtworkDtos.add(getArtworkWithImages(artwork.getId()).getImageDtoList());
            }
        }
        return responseArtworkDtos;
    }


    @Transactional
    public HttpStatus deleteArtwork(Long id) {
        Artwork artwork = artworkRepository.findLockedById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (orderPositions.existsByArtworkId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Das Kunstwerk gehört zu einer Bestellung.");
        }
        if (artwork.getImageEntity() != null) {
            imageService.deleteStoredFileAfterCommit(artwork.getImageEntity().getImgPath());
        }
        if (artwork.getGalleryThumbnail() != null) {
            imageService.deleteStoredFileAfterCommit(artwork.getGalleryThumbnail().getImgPath());
        }
        var detailImages = imageRepository.findByArtwork_IdAndArtworkDetailImageTrueOrderByImageId(id);
        detailImages.forEach(image -> imageService.deleteStoredFileAfterCommit(image.getImgPath()));
        imageRepository.deleteAll(detailImages);
        artworkRepository.delete(artwork);
        return HttpStatus.OK;
    }
}
