package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkRatingSummary;
import at.spengergasse.VAG_Diplomarbeit.service.ArtworkRatingService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/public/artworks/{artworkId}/rating")
@RequiredArgsConstructor
public class ArtworkRatingController {
    private final ArtworkRatingService ratings;

    @GetMapping
    ResponseEntity<ArtworkRatingSummary> summary(@PathVariable long artworkId,
            @CookieValue(name = ArtworkRatingVisitor.COOKIE_NAME, required = false) String cookie,
            HttpServletRequest request) {
        var visitor = ArtworkRatingVisitor.resolve(cookie, request);
        return visitor.response().body(ratings.summary(artworkId, visitor.id()));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ArtworkRatingSummary> rate(@PathVariable long artworkId,
            @CookieValue(name = ArtworkRatingVisitor.COOKIE_NAME, required = false) String cookie,
            @RequestBody JsonNode body) {
        var visitorId = ArtworkRatingVisitor.parse(cookie);
        JsonNode stars = body.path("stars");
        if (visitorId == null || !stars.isInt()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ratings.rate(artworkId, visitorId, stars.intValue()));
    }
}
