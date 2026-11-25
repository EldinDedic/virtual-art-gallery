package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.*;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.authentication.*;
import java.util.Map;
@RestController @RequestMapping("/api/public") @RequiredArgsConstructor
public class GalleryController {
 private final ArtworkService artworks;
 private final ArtistService artists;
 private final AuthenticationManager authentication;
 private final JwtService jwt;
 private final RegistrationService registration;
 private final UserService users; private final at.spengergasse.VAG_Diplomarbeit.service.mails.MailService mail;
 @PostMapping("/password-help") void passwordHelp(@RequestBody Map<String,String> body)throws Exception{var user=users.getUserByEmail(body.getOrDefault("email",""));if(user.isPresent())mail.sendPasswordRecoveryEmail(user.get());}
 @GetMapping("/artworks") Object artworks(){return artworks.getAllArtworkWithImages();}
 @GetMapping("/artists") Object artists(){return artists.getAllArtist();}
 @GetMapping("/artists/{id}/artworks") Object artistWorks(@PathVariable Long id){return artworks.getArtworksByArtist(id);}
 @PostMapping("/login") Object login(@RequestBody LogInDto dto){var a=authentication.authenticate(new UsernamePasswordAuthenticationToken(dto.getUsername(),dto.getPassword()));return Map.of("token",jwt.generateToken(a.getName()),"username",a.getName(),"roles",a.getAuthorities());}
 @PostMapping("/register") void register(@RequestBody CustomerDtos.RegistrationDto dto)throws Exception{if(dto.getUsername()==null || dto.getUsername().isBlank() || dto.getPassword()==null || dto.getPassword().length()<8 || dto.getEmail()==null || !at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(dto.getEmail())) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Ungültige Angaben"); if(registration.isThisUsernameRegistered(dto.getUsername()) || registration.isThisEmailRegistered(dto.getEmail())) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Konto existiert bereits"); registration.registerNewCustomer(dto);}
}


