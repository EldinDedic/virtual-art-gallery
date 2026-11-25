package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.CustomerDtos;
import at.spengergasse.VAG_Diplomarbeit.service.AddressService;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import jakarta.mail.MessagingException;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class RegistrationService {

    private final UserService userService;
    private final CustomerService customerService;
    private final AddressService addressService;
    private final MailService mailService;

    public RegistrationService(UserService userService,
                               CustomerService customerService,
                               AddressService addressService,
                               MailService mailService) {
        this.userService = userService;
        this.customerService = customerService;
        this.addressService = addressService;
        this.mailService = mailService;
    }

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public void registerNewCustomer(CustomerDtos.RegistrationDto customer)
            throws MessagingException {
        User newUser = userService.add(customer.getUsername(),
                customer.getPassword(),
                customer.getEmail(),
                Set.of(Role.CUSTOMER));
        if (Boolean.TRUE.equals(customer.getPrivacyAcknowledged())) {
            newUser.setPrivacyNoticeVersion("Demo-1");
            newUser.setPrivacyAcknowledgedAt(java.time.Instant.now());
        }
        Address newAddress = addressService.add(customer.getStreet(),
                customer.getHouseNumber(),
                customer.getZipCode(),
                customer.getCity(),
                customer.getCountry());
        Customer newCustomer = customerService.add(customer.getFirstname(),
                customer.getLastname(),
                customer.getBirthdate(),
                customer.getPhoneNumber(),
                newAddress,
                newUser);
        mailService.sendRegistrationConfirmationMail(newUser, newCustomer);
    }

    public boolean isThisUsernameRegistered(String username) {
        return userService.getUserByUsername(username).isPresent();
    }

    public boolean isThisEmailRegistered(String email) {
        return userService.getUserByEmail(email).isPresent();
    }
}

