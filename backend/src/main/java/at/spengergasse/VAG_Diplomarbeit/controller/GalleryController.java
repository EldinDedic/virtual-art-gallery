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
 private final GalleryReadService gallery;
 private final AuthenticationManager authentication;
 private final JwtService jwt;
 private final RegistrationService registration;
 private final PasswordResetService passwords;
 public record ResetRequest(String email) {}
 public record ResetCompletion(String token, String password) {}
 @PostMapping("/password-help") void passwordHelp(@RequestBody ResetRequest request) { passwords.request(request.email()); }
 @PostMapping("/password-reset") void passwordReset(@RequestBody ResetCompletion request) { passwords.complete(request.token(), request.password()); }
 @GetMapping("/artworks") Object artworks(){return gallery.artworks();}
 @GetMapping("/artists") Object artists(){return gallery.artists();}
 @GetMapping("/artists/{id}/artworks") Object artistWorks(@PathVariable Long id){return gallery.artistWorks(id);}
 @PostMapping("/login") Object login(@RequestBody LogInDto dto){if (!PasswordResetService.validPassword(dto.getPassword()) || dto.getUsername()==null || dto.getUsername().length()>256) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);var a=authentication.authenticate(new UsernamePasswordAuthenticationToken(dto.getUsername(),dto.getPassword()));return Map.of("token",jwt.generateToken(a.getName()),"username",a.getName(),"roles",a.getAuthorities());}
 @PostMapping("/register") void register(@RequestBody CustomerDtos.RegistrationDto dto)throws Exception{if(!Boolean.TRUE.equals(dto.getPrivacyAcknowledged()) || dto.getUsername()==null || dto.getUsername().isBlank() || !PasswordResetService.validPassword(dto.getPassword()) || dto.getUsername().length()>256 || dto.getFirstname()==null || dto.getFirstname().isBlank() || dto.getLastname()==null || dto.getLastname().isBlank() || dto.getEmail()==null || !at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(dto.getEmail())) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Ungültige Angaben"); if(registration.isThisUsernameRegistered(dto.getUsername()) || registration.isThisEmailRegistered(dto.getEmail())) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Konto existiert bereits"); registration.registerNewCustomer(dto);}
}
