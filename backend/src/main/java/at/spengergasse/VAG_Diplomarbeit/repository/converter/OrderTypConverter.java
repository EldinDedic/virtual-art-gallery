package at.spengergasse.VAG_Diplomarbeit.repository.converter;



import at.spengergasse.VAG_Diplomarbeit.domain.OrderTyp;
import at.spengergasse.VAG_Diplomarbeit.exception.DataQualityException;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter (autoApply = true)
public class OrderTypConverter implements AttributeConverter<OrderTyp, Character> {
    private static final String VALID_VALUES ="'R', 'B'";
    public static final String COLUMN_DEFINITION ="enum ("+VALID_VALUES+")";


    @Override
    public Character convertToDatabaseColumn(OrderTyp orderTyp) {

        return switch (orderTyp){
            case RENTING -> 'R';
            case BUYING -> 'U';
            case null ->  null;
        };
    }

    @Override
    public OrderTyp convertToEntityAttribute(Character dbData) {
        return switch (dbData) {
            case null -> null;
            case 'R','r' -> OrderTyp.RENTING;
            case 'U','u' -> OrderTyp.BUYING;
            default -> throw  DataQualityException.forInvalidOrderTypDbValue(dbData, OrderTyp.class,"'R', 'U'");
        };
    }
}
