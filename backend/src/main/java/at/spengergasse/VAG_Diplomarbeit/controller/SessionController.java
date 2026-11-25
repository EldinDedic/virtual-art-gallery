package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.service.authentication.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class SessionController {
    private final JwtService jwt;

    @GetMapping("/api/me")
    Object me(Authentication authentication) {
        return Map.of("username", authentication.getName(), "roles", authentication.getAuthorities());
    }

    @PostMapping("/api/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(Authentication authentication, @RequestHeader("Authorization") String authorization) {
        jwt.revokeToken(authorization.substring(7), authentication.getName());
    }
}
