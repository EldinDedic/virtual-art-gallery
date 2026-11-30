package at.spengergasse.VAG_Diplomarbeit.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.util.UUID;

record ArtworkRatingVisitor(UUID id, ResponseCookie newCookie) {
    static final String COOKIE_NAME = "vag-rating-visitor";

    static ArtworkRatingVisitor resolve(String cookie, HttpServletRequest request) {
        UUID id = parse(cookie);
        if (id != null) return new ArtworkRatingVisitor(id, null);

        id = UUID.randomUUID();
        var newCookie = ResponseCookie.from(COOKIE_NAME, id.toString())
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Strict")
                .path("/api/public/artworks")
                .maxAge(Duration.ofDays(365))
                .build();
        return new ArtworkRatingVisitor(id, newCookie);
    }

    ResponseEntity.BodyBuilder response() {
        var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (newCookie != null) response.header(HttpHeaders.SET_COOKIE, newCookie.toString());
        return response;
    }

    static UUID parse(String cookie) {
        if (cookie == null || cookie.length() != 36) return null;
        try {
            return UUID.fromString(cookie);
        } catch (IllegalArgumentException invalidUuid) {
            return null;
        }
    }
}
