package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.CustomerDtos;
import at.spengergasse.VAG_Diplomarbeit.service.AddressService;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

@Service
public class RegistrationService {
    private static final Duration VALIDITY = Duration.ofDays(1);
    private static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);

    private final UserService userService;
    private final CustomerService customerService;
    private final AddressService addressService;
    private final MailService mailService;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final String publicOrigin;

    public RegistrationService(UserService userService,
                               CustomerService customerService,
                               AddressService addressService,
                               MailService mailService,
                               UserRepository users,
                               ApplicationEventPublisher events,
                               @Value("${vag.public-origin}") String publicOrigin) {
        this.userService = userService;
        this.customerService = customerService;
        this.addressService = addressService;
        this.mailService = mailService;
        this.users = users;
        this.events = events;
        this.publicOrigin = publicOrigin;
    }

    @Transactional
    public void registerNewCustomer(CustomerDtos.RegistrationDto customer) {
        User newUser = userService.add(customer.getUsername(),
                customer.getPassword(),
                customer.getEmail(),
                Set.of(Role.CUSTOMER));
        newUser.setUnlocked(false);
        if (Boolean.TRUE.equals(customer.getPrivacyAcknowledged())) {
            newUser.setPrivacyNoticeVersion("Demo-1");
            newUser.setPrivacyAcknowledgedAt(java.time.Instant.now());
        }
        Address newAddress = addressService.add(customer.getStreet(),
                customer.getHouseNumber(),
                customer.getZipCode(),
                customer.getCity(),
                customer.getCountry());
        customerService.add(customer.getFirstname(),
                customer.getLastname(),
                customer.getBirthdate(),
                customer.getPhoneNumber(),
                newAddress,
                newUser);
        issueActivation(newUser, Instant.now());
    }

    @Transactional
    public void resend(String email) {
        if (email == null || email.length() > 256) return;
        Instant now = Instant.now();
        users.findLockedByEmail(email.trim())
                .filter(user -> !user.isUnlocked() && user.getActivationExpiresAt() != null)
                .filter(user -> !user.getActivationExpiresAt().minus(VALIDITY).plus(RESEND_INTERVAL).isAfter(now))
                .ifPresent(user -> issueActivation(user, now));
    }

    @Transactional
    public void activate(String token) {
        if (!AccountToken.validFormat(token)) throw invalidActivation();
        User user = users.findLockedByActivationTokenHash(AccountToken.hash(token))
                .filter(account -> !account.isUnlocked() && account.getActivationExpiresAt() != null
                        && account.getActivationExpiresAt().isAfter(Instant.now()))
                .orElseThrow(this::invalidActivation);
        user.setActivationTokenHash(null);
        user.setActivationExpiresAt(null);
        user.setUnlocked(true);
    }

    private void issueActivation(User user, Instant now) {
        String token = AccountToken.generate();
        user.setActivationTokenHash(AccountToken.hash(token));
        user.setActivationExpiresAt(now.plus(VALIDITY));
        events.publishEvent(new ActivationMail(user.getEmail(), publicOrigin + "/#/activate/" + token));
    }

    @TransactionalEventListener
    public void sendActivationMail(ActivationMail message) throws MessagingException {
        mailService.sendRegistrationActivationLink(message.email(), message.link());
    }

    private ResponseStatusException invalidActivation() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Bestätigungslink ist ungültig oder abgelaufen.");
    }

    public record ActivationMail(String email, String link) {}

    public boolean isThisUsernameRegistered(String username) {
        return userService.getUserByUsername(username).isPresent();
    }

    public boolean isThisEmailRegistered(String email) {
        return userService.getUserByEmail(email).isPresent();
    }
}

