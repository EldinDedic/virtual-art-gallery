package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.*;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.ArtistProfileDto;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkDetails;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ResponseArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.security.InputValidation;
import at.spengergasse.VAG_Diplomarbeit.security.LoginClientAddress;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import java.util.List;
import java.util.Map;
@RestController @RequestMapping("/api/public") @RequiredArgsConstructor
public class GalleryController {
 private final GalleryReadService gallery;
 private final AuthenticationManager authentication;
 private final LoginAttemptLimiter loginAttempts;
 private final LoginClientAddress loginClientAddress;
 private final JwtService jwt;
 private final RegistrationService registration;
 private final DemoPresentation demoPresentation;
 private final UserService userService;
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
 @PostMapping("/login")
 ResponseEntity<?> login(@RequestBody LogInDto dto, HttpServletRequest request) {
     String username = dto.getUsername();
     if (username != null && (username.isBlank() || username.length() > 256)) username = null;
     long retryAfter = loginAttempts.begin(loginClientAddress.resolve(request), username);
     if (retryAfter > 0) {
         return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                 .header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter))
                 .cacheControl(CacheControl.noStore()).build();
     }
     boolean failed = false;
     try {
         if (username == null || !PasswordResetService.validPassword(dto.getPassword())) {
             failed = true;
             return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
         }
         var user = authentication.authenticate(new UsernamePasswordAuthenticationToken(username, dto.getPassword()));
         return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                 Map.of("token", jwt.generateToken(user.getName()), "username", user.getName(), "roles", user.getAuthorities()));
     } catch (AuthenticationServiceException ex) {
         throw ex;
     } catch (AuthenticationException ex) {
         failed = true;
         return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
     } finally {
         loginAttempts.finish(username, failed);
     }
 }
 @GetMapping("/access-policy")
 ResponseEntity<DemoPresentation.AccessPolicy> accessPolicy() {
     return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(demoPresentation.accessPolicy(userService.hasAccountCapacity()));
 }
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
