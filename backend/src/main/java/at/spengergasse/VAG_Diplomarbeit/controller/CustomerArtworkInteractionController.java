package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.ArtworkStatistics;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CustomerArtworkState;
import at.spengergasse.VAG_Diplomarbeit.security.CustomUserDetails;
import at.spengergasse.VAG_Diplomarbeit.service.CustomerArtworkInteractionService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CustomerArtworkInteractionController {

    private final CustomerArtworkInteractionService interactions;

    @GetMapping("/api/customer/artwork-interactions")
    ResponseEntity<List<CustomerArtworkState>> states(@AuthenticationPrincipal CustomUserDetails customer) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(interactions.customerStates(customer.getUserId()));
    }

    @PutMapping("/api/customer/artwork-interactions/{artworkId}/view")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void view(@AuthenticationPrincipal CustomUserDetails customer, @PathVariable long artworkId) {
        interactions.view(customer.getUserId(), artworkId);
    }

    @PutMapping("/api/customer/artwork-interactions/{artworkId}/rating")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rate(@AuthenticationPrincipal CustomUserDetails customer, @PathVariable long artworkId, @RequestBody JsonNode body) {
        JsonNode stars = body.path("stars");
        if (!stars.isInt()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        interactions.rate(customer.getUserId(), artworkId, stars.intValue());
    }

    @PutMapping("/api/customer/artwork-interactions/{artworkId}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void favorite(@AuthenticationPrincipal CustomUserDetails customer, @PathVariable long artworkId, @RequestBody JsonNode body) {
        JsonNode favorite = body.path("favorite");
        if (!favorite.isBoolean()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        interactions.favorite(customer.getUserId(), artworkId, favorite.booleanValue());
    }

    @GetMapping({"/api/staff/artwork-statistics", "/api/admin/artwork-statistics"})
    ResponseEntity<List<ArtworkStatistics>> statistics() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(interactions.statistics());
    }
}
