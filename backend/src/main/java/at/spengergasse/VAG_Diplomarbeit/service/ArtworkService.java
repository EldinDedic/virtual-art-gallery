package at.spengergasse.VAG_Diplomarbeit.service;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CreateArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.OrderPositionRepository;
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
        String defaultImagePath = java.nio.file.Paths.get(defaultImage).toAbsolutePath().normalize().toString();



        // Schritt 1: Artwork erstellen und speichern
        Artwork artwork = Artwork.builder()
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

        artwork = artworkRepository.save(artwork);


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
//
//                ImageEntity imageEntity = imageService.saveNewImagePathForArtwork(imagePath, artwork);
//                imageEntities.add(imageEntity);
//            }
//        }
//        artwork.setImageEntityList(imageEntities);

        String imagePath;
        if (createArtworkDto.getCreateImageDto() != null && createArtworkDto.getCreateImageDto().getImage() != null) {
            imagePath = imageService.saveFile(createArtworkDto.getCreateImageDto().getImage(), "artwork");
        } else {
            imagePath = defaultImagePath;
        }

        ImageEntity imageEntity = imageService.saveNewImagePathForArtwork(imagePath, artwork);
        artwork.setImageEntity(imageEntity);


        if (createArtworkDto.getCreateTechniqueDto()!=null) {
            ResponseTechniqueDto responseTechniqueDto = techniqueService.saveNewTechnique(createArtworkDto.getCreateTechniqueDto());
            artwork.setTechnique(techniqueService.fromTechDtoToEntity(responseTechniqueDto));
        }
        artworkRepository.save(artwork);
        addDetailImages(artwork, createArtworkDto.getAdditionalImages());

        //Artwork artwork = fromDTOToEnity(createArtworkDto);

        // Artwork speichern
        //artworkRepository.save(artwork);


        return getArtworkWithImages(artwork.getId());
    }

    public void addDetailImages(Artwork artwork, List<MultipartFile> files) throws IOException {
        if (files == null || files.isEmpty()) return;

        var main = artwork.getImageEntity();
        boolean useFirstAsMain = main == null || imageService.isPlaceholderImage(main.getImgPath());
        int detailStart = useFirstAsMain ? 1 : 0;
        int existing = imageRepository.countByArtwork_IdAndArtworkDetailImageTrue(artwork.getId());
        if (existing + files.size() - detailStart > CreateArtworkDto.MAX_ADDITIONAL_IMAGES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pro Werk sind höchstens vier zusätzliche Bilder möglich.");
        }
        if (useFirstAsMain) replaceMainImage(artwork, files.getFirst());
        for (MultipartFile file : files.subList(detailStart, files.size())) {
            String path = imageService.saveFile(file, "artwork");
            imageService.saveNewImagePathForArtwork(path, artwork, true);
        }
    }

    public void replaceMainImage(Artwork artwork, MultipartFile file) throws IOException {
        String path = imageService.saveFile(file, "artwork");
        var main = artwork.getImageEntity();
        if (main == null) {
            artwork.setImageEntity(imageService.saveNewImagePathForArtwork(path, artwork));
        } else {
            imageService.deleteStoredFileAfterCommit(main.getImgPath());
            main.setImgPath(path);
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
        var detailImages = imageRepository.findByArtwork_IdAndArtworkDetailImageTrue(id);
        detailImages.forEach(image -> imageService.deleteStoredFileAfterCommit(image.getImgPath()));
        imageRepository.deleteAll(detailImages);
        artworkRepository.delete(artwork);
        return HttpStatus.OK;
    }
}
