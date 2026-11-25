package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.*;
import at.spengergasse.VAG_Diplomarbeit.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import jakarta.transaction.Transactional;
@RestController @RequestMapping("/api/admin") @RequiredArgsConstructor
public class ManagementController {
 private final TechniqueService techniques; private final ImageService images; private final ArtistService artists; private final ArtworkService artworks;
 private final ArtworkRepository artworkRepository; private final ArtistRepository artistRepository;
 @PostMapping("/artists") Object createArtist(@ModelAttribute CreateArtistDto dto)throws Exception{return artists.createArtist(dto);}
 @PutMapping("/artists/{id}") Object updateArtist(@PathVariable Long id,@ModelAttribute CreateArtistDto dto)throws Exception{
 return artists.updateArtist(UpdateArtistDto.builder().id(id).firstname(dto.getFirstname()).lastname(dto.getLastname()).birthdate(dto.getBirthdate()).phoneNumber(dto.getPhoneNumber()).bio(dto.getBio()).updateImageDto(dto.getCreateImageDto()==null?null:at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.UpdateImageDto.builder().image(dto.getCreateImageDto().getImage()).build()).build());
 }
 @DeleteMapping("/artists/{id}") void deleteArtist(@PathVariable Long id){artists.deleteArtist(id);}
 @PostMapping("/artworks") Object createArtwork(@ModelAttribute CreateArtworkDto dto)throws Exception{return artworks.createArtwork(dto);}
 @PutMapping("/artworks/{id}") @Transactional Object updateArtwork(@PathVariable Long id,@ModelAttribute CreateArtworkDto dto)throws Exception{
 var a=artworkRepository.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
 a.setTitle(dto.getTitle());a.setDescription(dto.getDescription());a.setPrice(dto.getPrice());a.setRentPrice(dto.getRentPrice());a.setCreationDate(dto.getCreationDate());a.setSize(dto.getSize());a.setAvailabilityStatus(dto.getAvailabilityStatus());a.setArtist(artistRepository.findById(dto.getArtistId()).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST)));
 if(dto.getCreateImageDto()!=null && dto.getCreateImageDto().getImage()!=null){String path=images.saveFile(dto.getCreateImageDto().getImage(),"artwork");if(a.getImageEntity()!=null)a.getImageEntity().setImgPath(path);else a.setImageEntity(images.saveNewImagePathForArtwork(path,a));} if(dto.getCreateTechniqueDto()!=null)a.setTechnique(techniques.fromTechDtoToEntity(techniques.saveNewTechnique(dto.getCreateTechniqueDto()))); artworkRepository.save(a);return artworks.getArtworkWithImages(id);
 }
 @DeleteMapping("/artworks/{id}") void deleteArtwork(@PathVariable Long id){artworks.deleteArtwork(id);}
}


