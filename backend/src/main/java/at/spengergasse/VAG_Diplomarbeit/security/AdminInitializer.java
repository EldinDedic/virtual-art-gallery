package at.spengergasse.VAG_Diplomarbeit.security;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.Collections;

@Component
public class AdminInitializer implements CommandLineRunner {

    @Autowired
    UserService userService;

    @Value("${admin.username}")
    private String adminUsername;

    @Value("${admin.password}")
    private String adminPassword;

    @Value("${admin.email}")
    private String adminEmail;

    @Value("${admin.registrationNumber}")
    private String adminRegistrationNumber;

    @Override
    public void run(String... args) throws Exception {
        if (adminPassword == null || adminPassword.isBlank()) {
            org.slf4j.LoggerFactory.getLogger(AdminInitializer.class).warn(
                "ADMIN_PASSWORD is unset; initial administrator account will not be created.");
            return;
        }
        if (userService.getUserByUsername(adminUsername).isPresent()) { return; }
        User user = new User();
        user.setUsername(adminUsername);
        user.setPassword(adminPassword);
        user.setEmail(adminEmail);
        user.setRoles(new java.util.HashSet<>(java.util.Set.of(Role.ADMIN)));
        user.setUnlocked(true);
        user.setRegistrationNumber(adminRegistrationNumber);
        userService.add(user);
    }
}


