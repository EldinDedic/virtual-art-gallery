package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.*;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ArtistProfileDto;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkDetails;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.security.InputValidation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.authentication.*;
import java.util.List;
import java.util.Map;
@RestController @RequestMapping("/api/public") @RequiredArgsConstructor
public class GalleryController {
 private final GalleryReadService gallery;
 private final AuthenticationManager authentication;
 private final JwtService jwt;
 private final RegistrationService registration;
 private final PasswordResetService passwords;
 private final Validator validator;
 private final org.springframework.boot.availability.ApplicationAvailability availability;
 @GetMapping("/ready")
 org.springframework.http.ResponseEntity<Void> ready() {
     var status = availability.getReadinessState() == org.springframework.boot.availability.ReadinessState.ACCEPTING_TRAFFIC
             ? org.springframework.http.HttpStatus.NO_CONTENT : org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
     return org.springframework.http.ResponseEntity.status(status).build();
 }
 public record ResetRequest(String email) {}
 public record ResetCompletion(String token, String password) {}
 @PostMapping("/employee-activation")
 void activateEmployee(@RequestBody EmployeeActivation request) {
   registration.activateEmployee(request.token(), request.password());
 }
 public record EmployeeActivation(String token, String password) {}
 public record ActivationRequest(String token) {}
 @PostMapping("/activate") void activate(@RequestBody ActivationRequest request) { registration.activate(request.token()); }
 @PostMapping("/registration-confirmation") void resendActivation(@RequestBody ResetRequest request) { registration.resend(request.email()); }
 @PostMapping("/password-help") void passwordHelp(@RequestBody ResetRequest request) { passwords.request(request.email()); }
 @PostMapping("/password-reset") void passwordReset(@RequestBody ResetCompletion request) { passwords.complete(request.token(), request.password()); }
 @GetMapping("/artworks")
 ResponseEntity<List<ResponseArtworkDto>> artworks(@RequestParam(required = false) Long artistId,
         @CookieValue(name = ArtworkRatingVisitor.COOKIE_NAME, required = false) String cookie,
         HttpServletRequest request) {
     var visitor = ArtworkRatingVisitor.resolve(cookie, request);
     return visitor.response().body(gallery.artworks(artistId, visitor.id()));
 }
 @GetMapping("/artworks/{id}/details")
 ResponseEntity<ArtworkDetails> artworkDetails(@PathVariable long id) {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(gallery.artworkDetails(id));
 }
 @GetMapping("/artwork-bookings")
 ResponseEntity<Map<Long, ResponseArtworkDto.BookingStatus>> artworkBookings() {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(gallery.bookingStatuses());
 }
 @GetMapping("/artworks/{id}/additional-images")
 List<ResponseImageDto> artworkDetailImages(@PathVariable long id) {
     return gallery.artworkDetailImages(id);
 }
 @GetMapping("/artists") Object artists(){return gallery.artists();}
 @GetMapping("/artists/{id}")
 ResponseEntity<ArtistProfileDto> artistProfile(@PathVariable Long id) {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(gallery.artistProfile(id));
 }
 @GetMapping("/artists/{id}/artworks")
 ResponseEntity<List<ResponseArtworkDto>> artistWorks(@PathVariable Long id) {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(gallery.artworks(id, null));
 }
 @PostMapping("/login") Object login(@RequestBody LogInDto dto){if (!PasswordResetService.validPassword(dto.getPassword()) || dto.getUsername()==null || dto.getUsername().length()>256) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);var a=authentication.authenticate(new UsernamePasswordAuthenticationToken(dto.getUsername(),dto.getPassword()));return Map.of("token",jwt.generateToken(a.getName()),"username",a.getName(),"roles",a.getAuthorities());}
 @PostMapping("/register")
 void register(@RequestBody CustomerDtos.RegistrationDto dto) {
     if (!validator.validate(dto, CustomerDtos.SelfRegistration.class).isEmpty()
             || !PasswordResetService.validPassword(dto.getPassword()) || !InputValidation.isEmailValid(dto.getEmail())) {
         throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ungültige Angaben");
     }
     if (registration.isThisUsernameRegistered(dto.getUsername()) || registration.isThisEmailRegistered(dto.getEmail())) {
         throw new ResponseStatusException(HttpStatus.CONFLICT, "Konto existiert bereits");
     }
     registration.registerNewCustomer(dto);
 }
}
