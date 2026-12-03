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
import org.springframework.data.domain.Pageable;
import jakarta.transaction.Transactional;
import jakarta.validation.Validator;
import java.util.Map;
@RestController @RequiredArgsConstructor
public class ProfileController {
 private final at.spengergasse.VAG_Diplomarbeit.service.mails.MailService mail; private final at.spengergasse.VAG_Diplomarbeit.service.AddressService addresses; private final UserService users;private final CustomerService customers;private final EmployeeService employees;private final PasswordEncoder passwords;
 private final LoginSessionService sessions;
 private final at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository accountRepository;
 private final PasswordResetService resets;
 private final Validator validator;
 private User user(Authentication a){return users.getUserByUsername(a.getName()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));}
 @GetMapping("/api/profile") Object profile(Authentication a){return profile(user(a));}
 private Object profile(User u){
 if(u.getRoles().contains(Role.CUSTOMER)) {var c=customers.getCustomerByUserId(u.getId()).orElseThrow();var d=new CustomerDtos.ProfileDto();d.setUsername(u.getUsername());d.setEmail(u.getEmail());d.setRegistrationNumber(u.getRegistrationNumber());d.setFirstname(c.getFirstname());d.setLastname(c.getLastname());d.setBirthdate(c.getBirthdate());d.setPhoneNumber(c.getPhoneNumber());if(c.getAddress()!=null){var x=c.getAddress();d.setStreet(x.getStreet());d.setHouseNumber(x.getHouseNumber());d.setCity(x.getCity());d.setZipCode(x.getZipCode());d.setCountry(x.getCountry());}return d;}
 if(u.getRoles().contains(Role.EMPLOYEE)){var e=employees.getEmployeeByRegistrationNumber(u.getRegistrationNumber()).orElseThrow();return new EmployeeDtos.ProfileDto(u.getEmail(),u.getUsername(),e.getFirstname(),e.getLastname(),e.getPhoneNumber(),u.getRegistrationNumber());}
 return new AdminDtos.ProfileDto(u.getEmail(),u.getUsername(),u.getRegistrationNumber());
 }
 @PutMapping("/api/profile") @Transactional Object update(Authentication a,@RequestBody CustomerDtos.ProfileDto dto){var u=user(a);save(u,dto);return profile(u);}
 private void save(User u,CustomerDtos.ProfileDto dto){
 if(dto.getEmail()==null||!at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(dto.getEmail()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 boolean emailChanged=!u.getEmail().equals(dto.getEmail());
 if(emailChanged && u.getActivationTokenHash()!=null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Für dieses Konto steht die E-Mail-Bestätigung aus.");
 u.setEmail(dto.getEmail());users.update(u);dto.setRegistrationNumber(u.getRegistrationNumber());dto.setUsername(u.getUsername());
 if(u.getRoles().contains(Role.CUSTOMER))customers.update(dto);
 else if(u.getRoles().contains(Role.EMPLOYEE))employees.update(u.getRegistrationNumber(),dto.getFirstname(),dto.getLastname(),dto.getPhoneNumber());
 if(emailChanged)notifyChange(u,false);
 }
 private void notifyChange(User u,boolean password){try {Object dto=profile(u);if(dto instanceof CustomerDtos.ProfileDto c){if(password)mail.sendCustomerConfirmationChangedPassword(c);else mail.sendCustomerConfirmationChangedEmail(c);}else if(dto instanceof EmployeeDtos.ProfileDto e){if(password)mail.sendEmployeeConfirmationChangedPassword(e);else mail.sendEmployeeConfirmationChangedEmail(e);}else if(dto instanceof AdminDtos.ProfileDto a){if(password)mail.sendAdminConfirmationChangedPassword(a);else mail.sendAdminConfirmationChangedEmail(a);}}catch(jakarta.mail.MessagingException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Bestätigung konnte nicht versendet werden",e);}}
 public record PasswordChange(String oldPassword,String newPassword){}
 @PostMapping("/api/profile/password") @Transactional void password(Authentication a,@RequestBody PasswordChange dto){var u=user(a);if(!PasswordResetService.validPassword(dto.oldPassword())||!PasswordResetService.validPassword(dto.newPassword())||!passwords.matches(dto.oldPassword(),u.getPassword()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);u.setPassword(passwords.encode(dto.newPassword()));u.setResetTokenHash(null);u.setResetExpiresAt(null);users.update(u);sessions.revokeAll(u.getId());notifyChange(u,true);}
 @GetMapping("/api/admin/accounts") Object accounts(){return users.getAll();}
 @GetMapping("/api/admin/accounts/{id}") Object account(@PathVariable Long id){return profile(users.get(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)));}
 @PostMapping("/api/admin/accounts/{id}/password-reset") void resetAccount(@PathVariable Long id){resets.request(users.get(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)).getEmail());}
 @PutMapping("/api/admin/accounts/{id}") @Transactional Object accountUpdate(@PathVariable Long id,@RequestBody CustomerDtos.ProfileDto dto){var u=accountRepository.findLockedById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));if(dto.getUsername()!=null&&!dto.getUsername().isBlank()){var existing=users.getUserByUsername(dto.getUsername());if(existing.isPresent()&&!existing.get().getId().equals(id))throw new ResponseStatusException(HttpStatus.CONFLICT);u.setUsername(dto.getUsername());}save(u,dto);return profile(u);}
 @PostMapping("/api/admin/accounts/{id}/lock") @Transactional void lock(Authentication a,@PathVariable Long id){var u=accountRepository.findLockedById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));if(u.getId().equals(user(a).getId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);if(u.getActivationTokenHash()!=null)throw new ResponseStatusException(HttpStatus.CONFLICT, "Für dieses Konto steht die E-Mail-Bestätigung aus.");u.setUnlocked(!u.isUnlocked());u.setResetTokenHash(null);u.setResetExpiresAt(null);users.update(u);sessions.revokeAll(id);}
 @PostMapping("/api/admin/accounts") @Transactional void createAccount(@RequestParam Role role,@RequestBody CustomerDtos.RegistrationDto dto)throws Exception{
 if (role == Role.CUSTOMER && !validator.validate(dto, CustomerDtos.AdminCustomerCreation.class).isEmpty()) {
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte prüfen Sie die Pflichtfelder und deren Format.");
 }
 if(dto.getUsername()==null||dto.getUsername().isBlank()||dto.getEmail()==null||!at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(dto.getEmail())||users.getUserByUsername(dto.getUsername()).isPresent()||users.getUserByEmail(dto.getEmail()).isPresent())throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 String password=at.spengergasse.VAG_Diplomarbeit.security.PasswordGenerator.generatePassword();var u=users.add(dto.getUsername(),password,dto.getEmail(),java.util.Set.of(role));
 if(role==Role.EMPLOYEE){
   employees.add(u,dto.getFirstname(),dto.getLastname(),dto.getPhoneNumber());
 } else if(role==Role.CUSTOMER){
   var address=addresses.add(dto.getStreet(),dto.getHouseNumber(),dto.getZipCode(),dto.getCity(),dto.getCountry());
   customers.add(dto.getFirstname(),dto.getLastname(),dto.getBirthdate(),dto.getPhoneNumber(),address,u);
 }
 resets.request(u.getEmail());
 }
 @DeleteMapping("/api/admin/accounts/{id}") @Transactional void deleteAccount(Authentication a,@PathVariable Long id){var u=users.get(id).orElseThrow();if(u.getId().equals(user(a).getId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);if(u.getRoles().contains(Role.CUSTOMER))customers.deleteCustomerByRegistrationNumber(u.getRegistrationNumber());if(u.getRoles().contains(Role.EMPLOYEE))employees.deleteEmployeeByRegistrationNumber(u.getRegistrationNumber());users.delete(id);}}
