package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkRatingSummary;
import at.spengergasse.VAG_Diplomarbeit.service.ArtworkRatingService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/public/artworks/{artworkId}/rating")
@RequiredArgsConstructor
public class ArtworkRatingController {
    private static final String VISITOR_COOKIE = "vag-rating-visitor";
    private final ArtworkRatingService ratings;

    @GetMapping
    ResponseEntity<ArtworkRatingSummary> summary(@PathVariable long artworkId,
            @CookieValue(name = VISITOR_COOKIE, required = false) String cookie, HttpServletRequest request) {
        UUID visitorId = visitorId(cookie);
        var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (visitorId == null) {
            visitorId = UUID.randomUUID();
            var visitorCookie = ResponseCookie.from(VISITOR_COOKIE, visitorId.toString())
                    .httpOnly(true)
                    .secure(request.isSecure())
                    .sameSite("Strict")
                    .path("/api/public/artworks")
                    .maxAge(Duration.ofDays(365))
                    .build();
            response.header(HttpHeaders.SET_COOKIE, visitorCookie.toString());
        }
        return response.body(ratings.summary(artworkId, visitorId));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ArtworkRatingSummary> rate(@PathVariable long artworkId,
            @CookieValue(name = VISITOR_COOKIE, required = false) String cookie, @RequestBody JsonNode body) {
        UUID visitorId = visitorId(cookie);
        JsonNode stars = body.path("stars");
        if (visitorId == null || !stars.isInt()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ratings.rate(artworkId, visitorId, stars.intValue()));
    }

    private UUID visitorId(String cookie) {
        if (cookie == null || cookie.length() != 36) {
            return null;
        }
        try {
            return UUID.fromString(cookie);
        } catch (IllegalArgumentException invalidUuid) {
            return null;
        }
    }
}
