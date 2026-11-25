package at.spengergasse.VAG_Diplomarbeit.security;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;

import java.util.List;

public class AuthenticationConstants {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_EMPLOYEE = "ROLE_EMPLOYEE";
    public static final String ROLE_CUSTOMER = "ROLE_CUSTOMER";

    public static List<String> roleToList(Role role) {
        return switch (role) {
            case ADMIN -> List.of(ROLE_ADMIN);
            case EMPLOYEE -> List.of(ROLE_EMPLOYEE);
            case CUSTOMER -> List.of(ROLE_CUSTOMER);
        };
    }

    private AuthenticationConstants() {}
}
