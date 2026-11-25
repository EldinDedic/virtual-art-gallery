package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.LoginSession;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.LoginSessionRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class LoginSessionService {
    private static final Duration IDLE_LIMIT = Duration.ofMinutes(30);
    private final LoginSessionRepository sessions;
    private final UserRepository users;

    public UUID open(String username, Instant now, Instant expiry) {
        var user = users.findByUsername(username).filter(account -> account.isUnlocked())
                .orElseThrow(() -> new BadCredentialsException("Anmeldung fehlgeschlagen."));
        sessions.deleteInactive(now, now.minus(IDLE_LIMIT));
        return sessions.save(new LoginSession(user, now, expiry)).getId();
    }

    public boolean touch(UUID id, String username) {
        var now = Instant.now();
        return sessions.touch(id, username, now, now.minus(IDLE_LIMIT)) == 1;
    }

    public void revoke(UUID id, String username) {
        sessions.deleteOwned(id, username);
    }

    public void revokeAll(long userId) {
        sessions.revokeAll(userId);
    }
}
