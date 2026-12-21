package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.*;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import jakarta.transaction.Transactional;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import at.spengergasse.VAG_Diplomarbeit.security.InputValidation;
import at.spengergasse.VAG_Diplomarbeit.security.PasswordGenerator;
@RestController @RequiredArgsConstructor
public class ProfileController {
 private final at.spengergasse.VAG_Diplomarbeit.service.mails.MailService mail; private final at.spengergasse.VAG_Diplomarbeit.service.AddressService addresses; private final UserService users;private final CustomerService customers;private final EmployeeService employees;private final PasswordEncoder passwords;
 private final LoginSessionService sessions;
 private final at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository accountRepository;
 private final PasswordResetService resets;
 private final RegistrationService registration;
 private final Validator validator;
 private final JwtService jwt;
 private User user(Authentication a){return users.getUserByUsername(a.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));}
 @GetMapping("/api/profile") Object profile(Authentication a){return profile(user(a));}
 private Object profile(User u){
 if(u.getRoles().contains(Role.CUSTOMER)) {var c=customers.getCustomerByUserId(u.getId()).orElseThrow();var d=new CustomerDtos.ProfileDto();d.setUsername(u.getUsername());d.setEmail(u.getEmail());d.setRegistrationNumber(u.getRegistrationNumber());d.setFirstname(c.getFirstname());d.setLastname(c.getLastname());d.setBirthdate(c.getBirthdate());d.setPhoneNumber(c.getPhoneNumber());if(c.getAddress()!=null){var x=c.getAddress();d.setStreet(x.getStreet());d.setHouseNumber(x.getHouseNumber());d.setCity(x.getCity());d.setZipCode(x.getZipCode());d.setCountry(x.getCountry());}return d;}
 if(u.getRoles().contains(Role.EMPLOYEE)){var e=employees.getEmployeeByRegistrationNumber(u.getRegistrationNumber()).orElseThrow();return new EmployeeDtos.ProfileDto(u.getEmail(),u.getUsername(),e.getFirstname(),e.getLastname(),e.getPhoneNumber(),u.getRegistrationNumber());}
 return new AdminDtos.ProfileDto(u.getEmail(),u.getUsername(),u.getRegistrationNumber());
 }
 @PutMapping("/api/profile") @Transactional Object update(Authentication a,@RequestBody CustomerDtos.ProfileDto dto){var u=user(a);save(u,dto,true);return profile(u);}
 private void save(User u,CustomerDtos.ProfileDto dto,boolean notify){
 String email = dto.getEmail() == null ? null : dto.getEmail().trim();
 if (!InputValidation.isEmailValid(email) || email.length() > 256) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 boolean emailChanged=!u.getEmail().equals(email);
 if(emailChanged && u.getActivationTokenHash()!=null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Für dieses Konto steht die E-Mail-Bestätigung aus.");
 if (emailChanged) {
   if (users.getUserByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "E-Mail-Adresse ist bereits vergeben.");
   clearReset(u);
 }
 u.setEmail(email);users.update(u);dto.setRegistrationNumber(u.getRegistrationNumber());dto.setUsername(u.getUsername());
 if(u.getRoles().contains(Role.CUSTOMER))customers.update(dto);
 else if(u.getRoles().contains(Role.EMPLOYEE))employees.update(u.getRegistrationNumber(),dto.getFirstname(),dto.getLastname(),dto.getPhoneNumber());
 if(emailChanged && notify)notifyChange(u,false);
 }

 private void clearReset(User user) {
   user.setResetTokenHash(null);
   user.setResetRequestedAt(null);
   user.setResetExpiresAt(null);
 }
 private void notifyChange(User u,boolean password){try {Object dto=profile(u);if(dto instanceof CustomerDtos.ProfileDto c){if(password)mail.sendCustomerConfirmationChangedPassword(c);else mail.sendCustomerConfirmationChangedEmail(c);}else if(dto instanceof EmployeeDtos.ProfileDto e){if(password)mail.sendEmployeeConfirmationChangedPassword(e);else mail.sendEmployeeConfirmationChangedEmail(e);}else if(dto instanceof AdminDtos.ProfileDto a){if(password)mail.sendAdminConfirmationChangedPassword(a);else mail.sendAdminConfirmationChangedEmail(a);}}catch(jakarta.mail.MessagingException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Bestätigung konnte nicht versendet werden",e);}}
 public record PasswordChange(String oldPassword,String newPassword){}
 @PostMapping("/api/profile/password") @Transactional void password(Authentication a,@RequestBody PasswordChange dto){var u=user(a);if(!PasswordResetService.validPassword(dto.oldPassword())||!PasswordResetService.validPassword(dto.newPassword())||!passwords.matches(dto.oldPassword(),u.getPassword()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);u.setPassword(passwords.encode(dto.newPassword()));u.setResetTokenHash(null);u.setResetExpiresAt(null);users.update(u);sessions.revokeAll(u.getId());notifyChange(u,true);}
 private record AccountListEntry(Long id, String username, String email, Set<Role> roles, String registrationNumber,
                                 boolean unlocked, boolean activationPending) {}

 @GetMapping("/api/admin/accounts")
 List<AccountListEntry> accounts() {
   return users.getAll().stream()
       .map(account -> new AccountListEntry(account.getId(), account.getUsername(), account.getEmail(),
           account.getRoles(), account.getRegistrationNumber(), account.isUnlocked(), account.getActivationTokenHash() != null))
       .toList();
 }
 @GetMapping("/api/admin/accounts/{id}") Object account(@PathVariable Long id){return profile(users.get(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)));}
 @PostMapping("/api/admin/accounts/{id}/password-reset") void resetAccount(@PathVariable Long id){resets.request(users.get(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)).getEmail());}
 @PostMapping("/api/admin/accounts/{id}/generated-password")
 @ResponseStatus(HttpStatus.NO_CONTENT)
 @Transactional
 void sendGeneratedPassword(@PathVariable Long id) {
   var account = accountRepository.findLockedById(id)
       .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
   if (!account.isUnlocked() || account.getActivationTokenHash() != null || !InputValidation.isEmailValid(account.getEmail())) {
     throw new ResponseStatusException(HttpStatus.CONFLICT, "Das Konto muss aktiv sein und eine gültige E-Mail-Adresse haben.");
   }
   String password = PasswordGenerator.generatePassword();
   account.setPassword(passwords.encode(password));
   clearReset(account);
   sessions.revokeAll(id);
   accountRepository.flush();
   try {
     mail.sendGeneratedAccountPassword(account.getEmail(), password);
   } catch (jakarta.mail.MessagingException | org.springframework.mail.MailException e) {
     throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Die Kennwort-E-Mail konnte nicht gesendet werden.");
   }
 }

 @PutMapping("/api/admin/accounts/{id}")
 @Transactional
 ResponseEntity<Object> accountUpdate(Authentication authentication, @PathVariable Long id,
                                      @RequestBody CustomerDtos.ProfileDto dto) {
   var account = accountRepository.findLockedById(id)
       .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
   Class<?> validationGroup = editValidationGroup(account);
   if (!validator.validate(dto, validationGroup).isEmpty()) {
     throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte füllen Sie alle Pflichtfelder aus.");
   }
   String username = dto.getUsername().trim();
   if (username.length() > 256) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
   boolean renamed = !account.getUsername().equals(username);
   boolean renamedOwnAccount = renamed && account.getUsername().equals(authentication.getName());
   try {
     if (renamed) {
       if (users.getUserByUsername(username).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT);
       account.setUsername(username);
       sessions.revokeAll(id);
     }
     save(account, dto, false);
     accountRepository.flush();
     var response = ResponseEntity.ok();
     if (renamedOwnAccount) {
       response.cacheControl(CacheControl.noStore()).header("X-VAG-Session-Token", jwt.generateToken(username));
     }
     return response.body(profile(account));
   } catch (DataIntegrityViolationException e) {
     throw new ResponseStatusException(HttpStatus.CONFLICT, "Benutzername oder E-Mail-Adresse ist bereits vergeben.");
   }
 }

 private Class<?> editValidationGroup(User account) {
   if (account.getRoles().contains(Role.CUSTOMER)) return CustomerDtos.CustomerAccountEdit.class;
   if (account.getRoles().contains(Role.EMPLOYEE)) return CustomerDtos.EmployeeAccountEdit.class;
   return CustomerDtos.AccountEdit.class;
 }

 @PostMapping("/api/admin/accounts/{id}/lock") @Transactional void lock(Authentication a,@PathVariable Long id){var u=accountRepository.findLockedById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));if(u.getId().equals(user(a).getId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);if(u.getActivationTokenHash()!=null)throw new ResponseStatusException(HttpStatus.CONFLICT, "Für dieses Konto steht die E-Mail-Bestätigung aus.");u.setUnlocked(!u.isUnlocked());u.setResetTokenHash(null);u.setResetExpiresAt(null);users.update(u);sessions.revokeAll(id);}
 @PostMapping("/api/admin/accounts") @Transactional void createAccount(@RequestParam Role role,@RequestBody CustomerDtos.RegistrationDto dto)throws Exception{
 if (role == Role.CUSTOMER && !validator.validate(dto, CustomerDtos.AdminCustomerCreation.class).isEmpty()) {
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte prüfen Sie die Pflichtfelder und deren Format.");
 }
 if(dto.getUsername()==null||dto.getUsername().isBlank()||dto.getEmail()==null||!at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(dto.getEmail())||users.getUserByUsername(dto.getUsername()).isPresent()||users.getUserByEmail(dto.getEmail()).isPresent())throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 String password=at.spengergasse.VAG_Diplomarbeit.security.PasswordGenerator.generatePassword();var u=users.add(dto.getUsername(),password,dto.getEmail(),java.util.Set.of(role));
 if(role==Role.EMPLOYEE){
   if (dto.getFirstname()==null || dto.getFirstname().isBlank() || dto.getLastname()==null || dto.getLastname().isBlank()) {
     throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vorname und Nachname sind erforderlich.");
   }
   employees.add(u,dto.getFirstname(),dto.getLastname(),dto.getPhoneNumber());
   registration.inviteEmployee(u);
   return;
 } else if(role==Role.CUSTOMER){
   var address=addresses.add(dto.getStreet(),dto.getHouseNumber(),dto.getZipCode(),dto.getCity(),dto.getCountry());
   customers.add(dto.getFirstname(),dto.getLastname(),dto.getBirthdate(),dto.getPhoneNumber(),address,u);
 }
 resets.request(u.getEmail());
 }
 @DeleteMapping("/api/admin/accounts/{id}")
 @Transactional
 void deleteAccount(Authentication authentication, @PathVariable Long id) {
   if (id.equals(user(authentication).getId())) {
     throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Das eigene Admin-Konto kann nicht gelöscht werden.");
   }
   var account = accountRepository.findLockedById(id)
       .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
   if (account.getRoles().contains(Role.CUSTOMER)) {
     customers.deleteCustomerByUserId(account.getId());
   }
   if (account.getRoles().contains(Role.EMPLOYEE)) {
     employees.deleteEmployeeByRegistrationNumber(account.getRegistrationNumber());
   }
   users.delete(id);
 }
}
