package at.spengergasse.VAG_Diplomarbeit.security;

import java.util.Random;

public class PasswordGenerator {

    public static String generatePassword() {
        String upperCaseCharacters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        String lowerCaseCharacters = "abcdefghijklmnopqrstuvwxyz";
        String digits = "0123456789";

        String values = upperCaseCharacters + lowerCaseCharacters + digits;

        Random randomGenerator = new Random();

        StringBuilder password = new StringBuilder();
        for (int i = 0; i < 13; i++) {
            password.append(values.
                    charAt(randomGenerator.nextInt(values.length())));
        }
        return password.toString();
    }
}
