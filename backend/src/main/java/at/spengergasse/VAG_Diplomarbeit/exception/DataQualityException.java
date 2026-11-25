package at.spengergasse.VAG_Diplomarbeit.exception;


import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;

public class DataQualityException extends RuntimeException{

    private DataQualityException(String message){
        super(message);
    }


    public static DataQualityException forInvalidAvailabilityStausDbValue(Character invalidValue, Class<AvailabilityStatus> enumClass, String validValues) {
        var msg = "Found an invalid db value (%c) for enum class '%s'! Valid values are: %s".formatted(invalidValue, enumClass.getSimpleName(), validValues);
        return new DataQualityException(msg);
    }

    public static DataQualityException forInvalidOrderTypDbValue(Character invalidValue, Class<OrderTyp> enumClass, String validValues) {
        var msg = "Found an invalid db value (%c) for enum class '%s'! Valid values are: %s".formatted(invalidValue, enumClass.getSimpleName(), validValues);
        return new DataQualityException(msg);
    }
    public static DataQualityException forInvalidOrderStatusDbValue(String invalidValue, Class<OrderStatus> enumClass, String validValues) {
        var msg = "Found an invalid db value (%s) for enum class '%s'! Valid values are: %s".formatted(invalidValue, enumClass.getSimpleName(), validValues);
        return new DataQualityException(msg);
    }

    public static DataQualityException forInvalidDbValue(String invalidValue, Class<Role> enumClass, String validValues) {
        var msg = "Found an invalid db value (%s) for enum class '%s'! Valid values are: %s"
                .formatted(invalidValue, enumClass.getSimpleName(), validValues);
        return new DataQualityException(msg);
    }
}
