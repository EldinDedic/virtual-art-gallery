package at.spengergasse.VAG_Diplomarbeit.security;

import java.security.SecureRandom;
import java.util.Base64;

public final class PasswordGenerator {
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordGenerator() {}

    public static String generatePassword() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
