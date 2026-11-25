package at.spengergasse.VAG_Diplomarbeit.repository.converter;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.exception.DataQualityException;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class RoleConverter implements AttributeConverter<Role, String> {

    private static final String VALID_VALUES = "'ADMIN', 'EMPLOYEE', 'CUSTOMER'";
    public static final String COLUMN_DEFINITION = "enum (" + VALID_VALUES + ")";

    @Override
    public String convertToDatabaseColumn(Role attribute) {
        return switch (attribute) {
            case ADMIN -> "ADMIN";
            case EMPLOYEE -> "EMPLOYEE";
            case CUSTOMER -> "CUSTOMER";
            case null -> null;
        };
    }

    @Override
    public Role convertToEntityAttribute(String dbData) {
        return switch (dbData.toUpperCase()) {
            case "ADMIN" -> Role.ADMIN;
            case "EMPLOYEE" -> Role.EMPLOYEE;
            case "CUSTOMER" -> Role.CUSTOMER;
            default -> throw DataQualityException.forInvalidDbValue(dbData, Role.class, VALID_VALUES);
        };
    }
}
