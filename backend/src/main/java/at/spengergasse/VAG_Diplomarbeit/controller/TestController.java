package at.spengergasse.VAG_Diplomarbeit.controller;



import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.CreateArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ResponseArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.UpdateArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CreateArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.CreateTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.CreateNewsletterDto;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.ResponseNewsletterDto;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.subscriberDTO.CreateSubscriberDto;
import at.spengergasse.VAG_Diplomarbeit.service.*;

import jakarta.mail.MessagingException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("api/")
public class TestController {

    private final ArtistService artistService;
    private final ArtworkService artworkService;
    private final TechniqueService techniqueService;
    private final NewsletterService newsletterService;
    private final SubscriberService subscriberService;

    @PostMapping(path = ("createartist"), consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseArtistDto> createArtist (@ModelAttribute CreateArtistDto createArtistDto) throws IOException {
        return new ResponseEntity<>(artistService.createArtist(createArtistDto), HttpStatus.CREATED);
    }

    @PostMapping(path = ("createartwork"), consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseArtworkDto> createArtwork(@Valid @ModelAttribute CreateArtworkDto createArtworkDto) throws IOException {
        return  new ResponseEntity<>(artworkService.createArtwork(createArtworkDto), HttpStatus.CREATED);
    }

    @GetMapping("artworks/{artworkId}/images")
    public ResponseEntity<ResponseArtworkDto> getArtwork(@PathVariable Long artworkId)  {
        return  new ResponseEntity<>(artworkService.getArtworkWithImages(artworkId), HttpStatus.CREATED);
    }
    @GetMapping("artworks/all")
    public ResponseEntity<List<ResponseArtworkDto>> getAllArtwork()  {
        return  new ResponseEntity<>(artworkService.getAllArtworkWithImages(), HttpStatus.CREATED);
    }
    @DeleteMapping("artworks/delele/{artworkId}")
    public HttpStatus deleteArtwork(@PathVariable Long artworkId)  {
        return  artworkService.deleteArtwork(artworkId);
    }
    @DeleteMapping("artist/delele/{aritstId}")
    public HttpStatus deleteArtist(@PathVariable Long aritstId)  {
        return  artistService.deleteArtist(aritstId);
    }

    @PostMapping("createtechnique")
    public ResponseEntity<ResponseTechniqueDto> createTechnique (@RequestBody CreateTechniqueDto createTechniqueDto){
        return new ResponseEntity<>(techniqueService.createTechnique(createTechniqueDto), HttpStatus.CREATED);
    }

    @PostMapping(path = ("createnewletter"), consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseNewsletterDto> createNewletter (@ModelAttribute CreateNewsletterDto createNewsletterDto) throws IOException {
        return new ResponseEntity<>(newsletterService.createNewsletter(createNewsletterDto), HttpStatus.CREATED);
    }

    @PostMapping( "createsubscriber")
    public ResponseEntity<Boolean> createSubscriber (@RequestBody CreateSubscriberDto createSubscriberDto){
        return new ResponseEntity<>(subscriberService.createSubscribe(createSubscriberDto), HttpStatus.CREATED);
    }
    @DeleteMapping("newsletter/delele/{newsletterId}")
    public HttpStatus deleteNewsletter(@PathVariable Long newsletterId)  {
        return  newsletterService.deleteNewsletter(newsletterId);
    }
    @GetMapping("artists/all")
    public ResponseEntity<List<ResponseArtistDto>> getAllArtists()  {
        return  new ResponseEntity<>(artistService.getAllArtist(), HttpStatus.CREATED);
    }
    @GetMapping("artists/{artistId}")
    public ResponseEntity<ResponseArtistDto> getArtist(@PathVariable Long artistId) throws IOException {
        return  new ResponseEntity<>(artistService.getArtist(artistId), HttpStatus.CREATED);
    }

    @GetMapping("newsletter/{newsletterId}")
    public ResponseEntity<ResponseNewsletterDto> getNewsletter(@PathVariable Long newsletterId)  {
        return  new ResponseEntity<>(newsletterService.getNewsletter(newsletterId), HttpStatus.CREATED);
    }

    @GetMapping("newsletter/all")
    public ResponseEntity<List<ResponseNewsletterDto>> getAllNewsletter()  {
        return  new ResponseEntity<>(newsletterService.getAllNewsletters(), HttpStatus.CREATED);
    }

    @PostMapping("sendNewsletter/{newsletterId}")
    public ResponseEntity<Boolean> sendNewsletterToSubscribers(@PathVariable Long newsletterId) throws MessagingException {
        return  new ResponseEntity<>(subscriberService.sendNewsToSubscribers(newsletterId), HttpStatus.OK);
    }
    @PutMapping(path = ("artist/updateartist"), consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseArtistDto> updateArtist(@ModelAttribute UpdateArtistDto updateArtistDto) throws IOException {
        return new ResponseEntity<>(artistService.updateArtist(updateArtistDto), HttpStatus.OK);
    }
}
