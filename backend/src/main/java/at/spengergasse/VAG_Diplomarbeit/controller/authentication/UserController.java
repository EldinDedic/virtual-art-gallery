package at.spengergasse.VAG_Diplomarbeit.controller.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.LogInDto;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.JwtService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/test")
public class UserController {

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserService userService;

    @GetMapping("/welcome")
    public String welcome() {
        return "Welcome! This endpoint is public and not secure.";
    }

    @GetMapping("/userProfile")
    public String userProfile() {
        return "Welcome to User Profile.";
    }

    @PostMapping("/addNewUser")
    public String addNewUser(@RequestBody User user) {
        return userService.add(user);
    }

    @GetMapping("/adminProfile")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public String adminProfile() {
        return "Welcome to Admin Profile";
    }

    @PostMapping("/generateToken")
    public String authenticateAndGetToken(@RequestBody LogInDto logInDto) {
        Authentication authentication = authenticationManager
                .authenticate(new UsernamePasswordAuthenticationToken(
                        logInDto.getUsername(),
                        logInDto.getPassword()));

        if (authentication.isAuthenticated()) {
            //CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
            return jwtService.generateToken(logInDto.getUsername());
        } else {
            throw new UsernameNotFoundException("Invalid user request!");
        }
    }
}
