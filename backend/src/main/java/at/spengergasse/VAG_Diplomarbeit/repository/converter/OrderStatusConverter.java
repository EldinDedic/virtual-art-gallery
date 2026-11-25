package at.spengergasse.VAG_Diplomarbeit.repository.converter;


import at.spengergasse.VAG_Diplomarbeit.domain.OrderStatus;
import at.spengergasse.VAG_Diplomarbeit.exception.DataQualityException;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter (autoApply = true)
public class OrderStatusConverter implements AttributeConverter<OrderStatus, String> {
    private static final String VALID_VALUES = "'PE', 'PA', 'PR', 'SH', 'CM', 'CA', 'RE', 'RJ'";
    public static final String COLUMN_DEFINITION = "enum (" + VALID_VALUES + ")";

    @Override
    public String convertToDatabaseColumn(OrderStatus attribute) {
        return switch (attribute) {
            case null -> null;
            case PENDING -> "PE";
            case PAID -> "PA";
            case PROCESSION -> "PR";
            case SHIPPED -> "SH";
            case COMPLETED -> "CM";
            case CANCELLED -> "CA";
            case REFUNDED -> "RE";
            case REJECTED -> "RJ";
        };
    }

    @Override
    public OrderStatus convertToEntityAttribute(String dbData) {
        return switch (dbData) {
            case null -> null;
            case "PE", "pe", "pE", "Pe" -> OrderStatus.PENDING;
            case "PA", "pa", "pA", "Pa" -> OrderStatus.PAID;
            case "PR", "pr", "pR", "Pr" -> OrderStatus.PROCESSION;
            case "SH", "sh", "sH", "Sh" -> OrderStatus.SHIPPED;
            case "CM", "cm", "cM", "Cm" -> OrderStatus.COMPLETED;
            case "CA", "ca", "cA", "Ca" -> OrderStatus.CANCELLED;
            case "RE", "re", "rE", "Re" -> OrderStatus.REFUNDED;
            case "RJ", "rj", "rJ", "Rj" -> OrderStatus.REJECTED;
            default -> throw DataQualityException.forInvalidOrderStatusDbValue(dbData, OrderStatus.class, VALID_VALUES);
        };
    }
}
