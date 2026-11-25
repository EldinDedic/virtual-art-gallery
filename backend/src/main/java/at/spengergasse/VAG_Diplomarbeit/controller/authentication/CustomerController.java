package at.spengergasse.VAG_Diplomarbeit.controller.authentication;

import at.spengergasse.VAG_Diplomarbeit.dto.authentication.LogInDto;
import at.spengergasse.VAG_Diplomarbeit.security.CustomUserDetails;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/customer")
public class CustomerController {

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtService jwtService;

    @PostMapping("/generateToken")
    public String authenticateAndGetToken(@RequestBody LogInDto logInDto) {
        Authentication authentication = authenticationManager
                .authenticate(new UsernamePasswordAuthenticationToken(
                        logInDto.getUsername(),
                        logInDto.getPassword()));

        if (authentication.isAuthenticated()) {
            CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
            return jwtService.generateToken(userDetails.getUsername());
        } else {
            throw new UsernameNotFoundException("Invalid user request! [Customer]");
        }
    }
}
