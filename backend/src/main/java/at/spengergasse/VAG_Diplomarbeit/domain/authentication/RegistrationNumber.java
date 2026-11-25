package at.spengergasse.VAG_Diplomarbeit.domain.authentication;

import jakarta.persistence.Embeddable;
import lombok.Builder;

import java.util.Random;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Builder

@Embeddable
public record RegistrationNumber(
        String registrationNumber
) {
    public static final int length = 10;
    public static final Pattern pattern = Pattern.compile("^[A-Z]{4}\\d{6}$");
    public static final Predicate<String> isValidRegistrationNumber = pattern.asMatchPredicate();

    public RegistrationNumber {
        if (registrationNumber == null) {
            throw new IllegalArgumentException("registrationNumber cannot be null");
        }
        if (!isValidRegistrationNumber.test(registrationNumber)) {
            throw new IllegalArgumentException("Invalid registration number: " + registrationNumber);
        }
    }

    public static String generateCustomerRegistrationNumber(String username) {
        StringBuilder registrationNumber = new StringBuilder();
        registrationNumber.append("C");
        registrationNumber.append(username.substring(0, 3).toUpperCase());
        registrationNumber.append(username.length() % 10);

        Random randomDigits = new Random();
        for (int i = 0; i < 5; i++) {
            registrationNumber.append(randomDigits.nextInt(10));
        }
        return registrationNumber.toString();
    }

    public static String generateEmployeeRegistrationNumber(String username) {
        StringBuilder registrationNumber = new StringBuilder();
        registrationNumber.append("E");
        registrationNumber.append(username.substring(0, 3).toUpperCase());
        registrationNumber.append(username.length() % 10);

        Random randomDigits = new Random();
        for (int i = 0; i < 5; i++) {
            registrationNumber.append(randomDigits.nextInt(10));
        }
        return registrationNumber.toString();
    }

    public static String generateAdminRegistrationNumber(String username) {
        StringBuilder registrationNumber = new StringBuilder();
        registrationNumber.append("A");
        registrationNumber.append(username.substring(0, 3).toUpperCase());
        registrationNumber.append(username.length() % 10);

        Random randomDigits = new Random();
        for (int i = 0; i < 5; i++) {
            registrationNumber.append(randomDigits.nextInt(10));
        }
        return registrationNumber.toString();
    }
}
