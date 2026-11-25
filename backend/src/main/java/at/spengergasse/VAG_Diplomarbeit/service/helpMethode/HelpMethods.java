package at.spengergasse.VAG_Diplomarbeit.service.helpMethode;



import at.spengergasse.VAG_Diplomarbeit.exception.EmptyOptionalExeption;
import lombok.AllArgsConstructor;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

@AllArgsConstructor
public class HelpMethods {

    public static  <T> T getEntityFromOptional(Optional<T> optional) {
        if (optional.isEmpty()){
            throw EmptyOptionalExeption.EmptyOptionalfromDb(optional);
        }
        return optional.get();
    }
    public static LocalDate convertToDate(String date) {
        // Define the formatter for the specific date format
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

        // Parse the date string to a LocalDate and throw IllegalArgumentException if invalid
        if (date == null || date.isBlank()) {
            throw new IllegalArgumentException("Date string cannot be null or empty");
        }

        return LocalDate.parse(date, formatter);
    }

}
