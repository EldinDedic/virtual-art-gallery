package at.spengergasse.VAG_Diplomarbeit.service;



import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtistProfile;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.CreateArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ResponseArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.UpdateArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;
import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
//@AllArgsConstructor
@RequiredArgsConstructor
public class ArtistService {

    private final ArtistRepository artistRepository;
    private final at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository artworkRepository;
    private final ImageService imageService;
    private final ArtworkService artworks;

    @Value("${mim.default.image}")
    private String defaultImagerelativ;
    public ResponseArtistDto createArtist(CreateArtistDto createArtistDto) throws IOException {
        String defaultImagePath = Paths.get(defaultImagerelativ).toAbsolutePath().normalize().toString();

        Artist artist = Artist.builder()
                .firstname(createArtistDto.getFirstname())
                .lastname(createArtistDto.getLastname())
                .birthdate(createArtistDto.getBirthdate())
                .bio(createArtistDto.getBio())
                .build();
        updateProfile(artist, createArtistDto.getProfile(), createArtistDto.getPhoneNumber());

        artistRepository.save(artist);

        String imagePath;
        if (createArtistDto.getCreateImageDto() != null && createArtistDto.getCreateImageDto().getImage() != null) {
            imagePath = imageService.saveFile(createArtistDto.getCreateImageDto().getImage(), "artist");
        } else {
            imagePath = defaultImagePath;
        }

        ImageEntity imageEntity = imageService.saveNewImagePathForAritst(imagePath, artist);
        artist.setImageEntity(imageEntity);
        artistRepository.save(artist);

        return fromEntityToDTO(artist);
    }


    public List<ResponseArtistDto> getAllArtist(){

        List<Artist> artistList=artistRepository.findAll();

        if (artistList==null){
            return new ArrayList<>();
        }

        return artistList.stream().map(artist-> {
            try {
                return fromEntityToDTO(artist);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }).collect(Collectors.toList());
    }

    public ResponseArtistDto getArtist(Long artistId) throws IOException {
        return fromEntityToDTO(HelpMethods.getEntityFromOptional(artistRepository.findById(artistId)));
    }

    private ResponseArtistDto fromEntityToDTO(Artist artist) throws IOException {

        Long imageId = artist.getImageId();
        ResponseImageDto responseImageDto = imageId == null ? null : ResponseImageDto.builder()
                .imageId(imageId)
                .image(imageService.takeImage(imageId))
                .build();

        return ResponseArtistDto.builder()
                .artistId(artist.getArtistId())
                .firstname(artist.getFirstname())
                .lastname(artist.getLastname())
                .birthdate(artist.getBirthdate())
                .phoneNumber(artist.getPhoneNumber())
                .bio(artist.getBio())
                .profile(artist.getProfile())
                //.companyName(artist.getCompanyName())
                //.studioName(artist.getStudioName())
                .imageEntity(responseImageDto)
                .build();
    }
    @org.springframework.transaction.annotation.Transactional
    public HttpStatus deleteArtist(Long id) {
        var artist = artistRepository.findById(id).orElseThrow(
                () -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND));
        for (long artworkId : artworkRepository.findIdsByArtist(id)) {
            artworks.deleteArtwork(artworkId);
        }
        if (artist.getArtworkList() != null) artist.getArtworkList().clear();
        if (artist.getImageId() != null) imageService.deleteStoredFileAfterCommit(artist.getImageEntity());
        artistRepository.delete(artist);
        return HttpStatus.OK;
    }

    public ResponseArtistDto updateArtist(UpdateArtistDto updateArtistDto) throws IOException {

        Artist artist= HelpMethods.getEntityFromOptional(artistRepository.findById(updateArtistDto.getId()));

        updateProfile(artist, updateArtistDto.getProfile(), updateArtistDto.getPhoneNumber());
        artist.setFirstname(updateArtistDto.getFirstname());
        artist.setLastname(updateArtistDto.getLastname());
        artist.setBirthdate(updateArtistDto.getBirthdate());
        artist.setBio(updateArtistDto.getBio());

        var updateImage = updateArtistDto.getUpdateImageDto();
        if (updateImage != null && updateImage.getImage() != null) {
            Long imageId = artist.getImageId();
            byte[] currentImage = imageId == null ? null : imageService.takeImage(imageId);
            if (!imageService.isImageSame(updateImage.getImage(), currentImage)) {
                String imagePath = imageService.saveFile(updateImage.getImage(), "artist");
                artist.setImageEntity(imageService.saveNewImagePathForAritst(imagePath, artist));
            }
        }
        artistRepository.save(artist);

        return fromEntityToDTO(artist);
    }

    private void updateProfile(Artist artist, ArtistProfile submitted, String phoneNumber) {
        ArtistProfile current = artist.getProfile();
        ArtistProfile next = submitted == null ? current : submitted;
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));

        if (submitted == null || !admin) {
            if (submitted != null && submitted.isContactPublic()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
            // Approval applies to the contact values that an administrator approved.
            next.setContactPublic(current.isContactPublic()
                    && Objects.equals(current.getEmail(), next.getEmail())
                    && Objects.equals(artist.getPhoneNumber(), phoneNumber));
        }
        artist.setProfile(next);
        artist.setPhoneNumber(phoneNumber);
    }
}




