package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.security.CustomUserDetails;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.Map;
import java.util.function.Function;

@Service
public class JwtService {
    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final long TOKEN_LIFETIME_MS = 30 * 60 * 1000L;
    private final Key signingKey;

    public JwtService(
            @Value("${vag.security.jwt.secret-base64:}") String configuredSecret,
            @Value("${vag.security.jwt.require-configured:false}") boolean requireConfiguredKey) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (requireConfiguredKey) {
                throw new IllegalStateException("JWT_SECRET_BASE64 must be configured in this environment");
            }
            // Development only: restart invalidates existing tokens. Never commit a shared key.
            this.signingKey = Keys.secretKeyFor(SignatureAlgorithm.HS256);
            log.warn("JWT_SECRET_BASE64 is unset: using a temporary signing key for this process. "
                    + "Configure JWT_SECRET_BASE64 and JWT_SECRET_REQUIRED=true for deployment.");
        } else {
            try {
                this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(configuredSecret));
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("JWT_SECRET_BASE64 must be a Base64-encoded key of at least 256 bits", ex);
            }
        }
    }

    public String generateToken(String userName) {
        var now = new Date();
        return Jwts.builder()
                .setClaims(Map.of())
                .setSubject(userName)
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + TOKEN_LIFETIME_MS))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public Boolean validateToken(String token, CustomUserDetails userDetails) {
        return extractUsername(token).equals(userDetails.getUsername()) && !isTokenExpired(token);
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        Claims claims = Jwts.parserBuilder().setSigningKey(signingKey).build().parseClaimsJws(token).getBody();
        return claimsResolver.apply(claims);
    }

    private Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }
}
