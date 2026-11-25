package at.spengergasse.VAG_Diplomarbeit.security;

import java.util.regex.Pattern;

public class InputValidation {

    public static boolean isEmailValid(String email) {

        // Regular expression to match valid email formats
        String emailRegex = "^[a-zA-Z0-9_+&*-]+(?:\\.[a-zA-Z0-9_+&*-]+)*@" +
                "(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,7}$";

        // Compile the regex
        Pattern p = Pattern.compile(emailRegex);

        // Check if email matches the pattern
        return email != null && p.matcher(email).matches();
    }

    public static boolean passwordIsValid(String password) {
        String passwordRegex = "^[A-Za-z0-9]{12,}$";
        Pattern p = Pattern.compile(passwordRegex);
        return password != null && p.matcher(password).matches();
    }

    public static boolean usernameIsValid(String username) {
        String usernameRegex = "^[a-zA-Z0-9_-]+$";
        Pattern p = Pattern.compile(usernameRegex);
        return username != null && p.matcher(username).matches();
    }

    public static boolean phoneNumberIsValid(String phoneNumber) {
        String phoneNumberRegex = "^(\\+49|0049|0)[1-9][0-9]{1,4}[ \\-/]?[0-9]{2,5}[ \\-/]?[0-9]{2,5}[ \\-/]?[0-9]{0,5}$"
                + "|^(\\+43|0043|0)[1-9][0-9]{3,12}$"
                + "|^(\\+41|0041|0)[1-9][0-9]{1,9}$";
        Pattern p = Pattern.compile(phoneNumberRegex);
        return phoneNumber != null && p.matcher(phoneNumber).matches();
    }

    public static boolean nameIsValid(String firstName) {
        String firstNameRegex = "^[A-ZÄÖÜ][a-zA-Z äöüß-]*$";
        Pattern p = Pattern.compile(firstNameRegex);
        return firstName != null && p.matcher(firstName).matches();
    }

    public static boolean houseNumberIsValid(String houseNumber) {
        String houseNumberRegex = "^\\d+(\\/\\d+)*$";
        Pattern p = Pattern.compile(houseNumberRegex);
        return houseNumber != null && p.matcher(houseNumber).matches();
    }

    public static boolean zipCodeIsValid(String zipCode) {
        String zipCodeRegex = "^(\\d{4}|\\d{5})$";
        Pattern p = Pattern.compile(zipCodeRegex);
        return zipCode != null && p.matcher(zipCode).matches();
    }
}
