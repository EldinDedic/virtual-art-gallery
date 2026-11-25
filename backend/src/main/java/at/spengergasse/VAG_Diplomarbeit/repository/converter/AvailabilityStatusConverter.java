package at.spengergasse.VAG_Diplomarbeit.repository.converter;


import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.exception.DataQualityException;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class AvailabilityStatusConverter implements AttributeConverter<AvailabilityStatus, Character> {
    private static final String VALID_VALUES ="'R', 'U', 'N', 'B'";
    public static final String COLUMN_DEFINITION ="enum ("+VALID_VALUES+")";


    @Override
    public Character convertToDatabaseColumn(AvailabilityStatus availabilityStatus) {

        return switch (availabilityStatus){
            case RENTING -> 'R';
            case BUYING -> 'U';
            case NOT_AVAILABLE -> 'N';
            case BOTH -> 'B';
            case null ->  null;
        };
    }

    @Override
    public AvailabilityStatus convertToEntityAttribute(Character dbData) {
        return switch (dbData) {
            case null -> null;
            case 'R','r' -> AvailabilityStatus.RENTING;
            case 'U','u' -> AvailabilityStatus.BUYING;
            case 'N','n' -> AvailabilityStatus.NOT_AVAILABLE;
            case 'B','b' -> AvailabilityStatus.BOTH;
            default -> throw  DataQualityException.forInvalidAvailabilityStausDbValue(dbData, AvailabilityStatus.class,"'R', 'U', 'U', 'B'");
        };
    }
}


