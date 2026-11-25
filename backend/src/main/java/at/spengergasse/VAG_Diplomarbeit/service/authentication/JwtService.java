package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.security.CustomUserDetails;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    private static final Duration LIFETIME = Duration.ofHours(8);
    private final Key signingKey;
    private final JwtParser parser;
    private final LoginSessionService sessions;

    public JwtService(@Value("${vag.security.jwt.secret-base64:}") String configuredSecret,
                      @Value("${vag.security.jwt.require-configured:true}") boolean requireConfiguredKey,
                      LoginSessionService sessions) {
        this.sessions = sessions;
        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (requireConfiguredKey) {
                throw new IllegalStateException("JWT_SECRET_BASE64 must be configured in this environment");
            }
            signingKey = Keys.secretKeyFor(SignatureAlgorithm.HS256);
        } else {
            try {
                signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(configuredSecret));
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("JWT_SECRET_BASE64 must be a Base64-encoded key with at least 256 bits");
            }
        }
        parser = Jwts.parserBuilder().setSigningKey(signingKey).build();
    }

    public String generateToken(String username) {
        var now = Instant.now();
        var expires = now.plus(LIFETIME);
        UUID id = sessions.open(username, now, expires);
        return Jwts.builder().setId(id.toString()).setSubject(username)
                .setIssuedAt(Date.from(now)).setExpiration(Date.from(expires))
                .signWith(signingKey, SignatureAlgorithm.HS256).compact();
    }

    public boolean validateToken(String token, CustomUserDetails user) {
        Claims claims = claims(token);
        return user.getUsername().equals(claims.getSubject()) && sessions.touch(sessionId(claims), user.getUsername());
    }

    public String extractUsername(String token) {
        return claims(token).getSubject();
    }

    public void revokeToken(String token, String username) {
        Claims claims = claims(token);
        if (username.equals(claims.getSubject())) sessions.revoke(sessionId(claims), username);
    }

    private Claims claims(String token) {
        return parser.parseClaimsJws(token).getBody();
    }

    private UUID sessionId(Claims claims) {
        if (claims.getId() == null) throw new JwtException("Session is required");
        return UUID.fromString(claims.getId());
    }
}
