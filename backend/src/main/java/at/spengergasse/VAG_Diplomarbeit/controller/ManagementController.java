package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ArtworkImageEditorDto;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkDetails;
import at.spengergasse.VAG_Diplomarbeit.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.util.List;
@RestController @RequestMapping("/api/admin") @RequiredArgsConstructor
public class ManagementController {
 private final TechniqueService techniques; private final ArtistService artists; private final ArtworkService artworks;
 private final ArtworkRepository artworkRepository; private final ArtistRepository artistRepository;
 private final GalleryReadService gallery;
 @GetMapping("/artist-profiles/{id}")
 ResponseEntity<ArtistProfileDto> artistProfile(@PathVariable Long id) {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(gallery.adminArtistProfile(id));
 }
 @GetMapping("/artists/{id}") Object artistDetails(@PathVariable Long id)throws Exception{return artists.getArtist(id);}
 @PostMapping("/artists") @Transactional(rollbackOn = Exception.class) Object createArtist(@Valid @ModelAttribute CreateArtistDto dto)throws Exception{return artists.createArtist(dto);}
 @PutMapping("/artists/{id}") @Transactional(rollbackOn = Exception.class) Object updateArtist(@PathVariable Long id,@Valid @ModelAttribute CreateArtistDto dto)throws Exception{
 return artists.updateArtist(UpdateArtistDto.builder().id(id).firstname(dto.getFirstname()).lastname(dto.getLastname()).birthdate(dto.getBirthdate()).phoneNumber(dto.getPhoneNumber()).bio(dto.getBio()).profile(dto.getProfile()).updateImageDto(dto.getCreateImageDto()==null?null:at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.UpdateImageDto.builder().image(dto.getCreateImageDto().getImage()).build()).build());
 }
 @DeleteMapping("/artists/{id}") void deleteArtist(@PathVariable Long id){artists.deleteArtist(id);}
 @GetMapping("/artworks/{id}/images")
 ResponseEntity<List<ArtworkImageEditorDto>> artworkImages(@PathVariable long id) {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(artworks.imagesForEditing(id));
 }
 @GetMapping("/artworks/{id}/details")
 ResponseEntity<ArtworkDetails> artworkDetails(@PathVariable long id) {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(artworks.detailsForEditing(id));
 }
 @PostMapping("/artworks") @Transactional(rollbackOn = Exception.class) Object createArtwork(@Valid @ModelAttribute CreateArtworkDto dto)throws Exception{return artworks.createArtwork(dto);}
 @PutMapping("/artworks/{id}") @Transactional(rollbackOn = Exception.class) Object updateArtwork(@PathVariable Long id,@Valid @ModelAttribute CreateArtworkDto dto)throws Exception{
 var a=artworkRepository.findLockedById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
 artworks.updateArtworkDetails(a, dto.getDetails());
 a.setTitle(dto.getTitle());a.setDescription(dto.getDescription());a.setPrice(dto.getPrice());a.setRentPrice(dto.getRentPrice());a.setCreationDate(dto.getCreationDate());a.setSize(dto.getSize());a.setAvailabilityStatus(dto.getAvailabilityStatus());a.setArtist(artistRepository.findById(dto.getArtistId()).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST)));
 if (dto.getCreateTechniqueDto() != null) {
     a.setTechnique(techniques.fromTechDtoToEntity(techniques.saveNewTechnique(dto.getCreateTechniqueDto())));
 } else if (dto.getDetails() != null) {
     a.setTechnique(null);
 }
 artworks.updateArtworkImages(a, dto);
 artworkRepository.save(a);
 return artworks.getArtworkWithImages(id);
 }
 @DeleteMapping("/artworks/{id}") void deleteArtwork(@PathVariable Long id){artworks.deleteArtwork(id);}
}
