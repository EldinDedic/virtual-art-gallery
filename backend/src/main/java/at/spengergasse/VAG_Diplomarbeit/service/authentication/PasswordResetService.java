package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

@Service
public class PasswordResetService {
    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration VALIDITY = Duration.ofMinutes(15);
    private static final Duration REQUEST_INTERVAL = Duration.ofMinutes(1);

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final LoginSessionService sessions;
    private final ApplicationEventPublisher events;
    private final MailService mail;
    private final TaskExecutor mailExecutor;
    private final String publicOrigin;

    public PasswordResetService(UserRepository users, PasswordEncoder passwords, LoginSessionService sessions,
                                ApplicationEventPublisher events, MailService mail,
                                @Qualifier("applicationTaskExecutor") TaskExecutor mailExecutor,
                                @Value("${vag.public-origin}") String publicOrigin) {
        this.users = users;
        this.passwords = passwords;
        this.sessions = sessions;
        this.events = events;
        this.mail = mail;
        this.mailExecutor = mailExecutor;
        this.publicOrigin = publicOrigin;
    }

    @Transactional
    public void request(String email) {
        if (email == null || email.length() > 256 || !email.contains("@")) return;
        var account = users.findLockedByEmail(email.trim()).filter(user -> user.isUnlocked());
        if (account.isEmpty()) return;
        var user = account.get();
        var now = Instant.now();
        if (user.getResetRequestedAt() != null && user.getResetRequestedAt().plus(REQUEST_INTERVAL).isAfter(now)) {
            return;
        }

        String token = AccountToken.generate();
        user.setResetTokenHash(AccountToken.hash(token));
        user.setResetRequestedAt(now);
        user.setResetExpiresAt(now.plus(VALIDITY));
        events.publishEvent(new ResetMail(user.getEmail(), publicOrigin + "/#/reset/" + token));
    }

    @Transactional
    public void complete(String token, String password) {
        if (!AccountToken.validFormat(token) || !validPassword(password)) {
            throw invalidReset();
        }

        var user = users.findLockedByResetTokenHash(AccountToken.hash(token)).filter(account -> account.isUnlocked())
                .orElseThrow(this::invalidReset);
        if (user.getResetExpiresAt() == null || !user.getResetExpiresAt().isAfter(Instant.now())) {
            throw invalidReset();
        }
        user.setPassword(passwords.encode(password));
        user.setResetTokenHash(null);
        user.setResetExpiresAt(null);
        sessions.revokeAll(user.getId());
    }

    public static boolean validPassword(String password) {
        return password != null && password.length() >= 8
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    @TransactionalEventListener
    public void sendResetMail(ResetMail event) {
        mailExecutor.execute(() -> {
            try {
                mail.sendPasswordResetLink(event.email(), event.link());
            } catch (RuntimeException | jakarta.mail.MessagingException exception) {
                LOG.warn("Passwort-Reset-E-Mail konnte nicht übergeben werden.");
            }
        });
    }

    private ResponseStatusException invalidReset() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Reset-Link ist ungültig oder abgelaufen.");
    }

    public record ResetMail(String email, String link) {}
}
