package at.spengergasse.VAG_Diplomarbeit.dto.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

public class CustomerDtos {

    public interface AdminCustomerCreation {}
    public interface AccountEdit {}
    public interface EmployeeAccountEdit extends AccountEdit {}
    public interface CustomerAccountEdit extends EmployeeAccountEdit {}

    @NotBlank
    @Pattern(regexp = "(?sU).*\\S.*")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target(ElementType.FIELD)
    @Retention(RetentionPolicy.RUNTIME)
    private @interface RequiredText {
        String message() default "{jakarta.validation.constraints.NotBlank.message}";
        Class<?>[] groups() default {};
        Class<? extends Payload>[] payload() default {};
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class RegistrationDto {
        @RequiredText(groups = AdminCustomerCreation.class)
        @Email(groups = AdminCustomerCreation.class)
        @Size(max = 256, groups = AdminCustomerCreation.class)
        private String email;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 256, groups = AdminCustomerCreation.class)
        private String username;
        private String password;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 256, groups = AdminCustomerCreation.class)
        private String firstname;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 256, groups = AdminCustomerCreation.class)
        private String lastname;
        @NotNull(groups = AdminCustomerCreation.class)
        @Past(groups = AdminCustomerCreation.class)
        private LocalDate birthdate;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 20, groups = AdminCustomerCreation.class)
        @Pattern(regexp = "\\+?(?=[0-9 ./()-]*[0-9])[0-9 ./()-]+", groups = AdminCustomerCreation.class)
        private String phoneNumber;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 255, groups = AdminCustomerCreation.class)
        private String street;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 255, groups = AdminCustomerCreation.class)
        private String houseNumber;
        @NotNull(groups = AdminCustomerCreation.class)
        @Positive(groups = AdminCustomerCreation.class)
        private Integer zipCode;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 255, groups = AdminCustomerCreation.class)
        private String city;
        @RequiredText(groups = AdminCustomerCreation.class)
        @Size(max = 255, groups = AdminCustomerCreation.class)
        private String country;
        private Boolean privacyAcknowledged;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreationDto {
        private String email;
        private String username;
        private String firstname;
        private String lastname;
        private LocalDate birthdate;
        private String phoneNumber;
        private String street;
        private String houseNumber;
        private Integer zipCode;
        private String city;
        private String country;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileDto {
        @RequiredText(groups = AccountEdit.class)
        private String email;
        @RequiredText(groups = AccountEdit.class)
        private String username;
        @RequiredText(groups = EmployeeAccountEdit.class)
        private String firstname;
        @RequiredText(groups = EmployeeAccountEdit.class)
        private String lastname;
        @NotNull(groups = CustomerAccountEdit.class)
        private LocalDate birthdate;
        @RequiredText(groups = EmployeeAccountEdit.class)
        private String phoneNumber;
        @RequiredText(groups = CustomerAccountEdit.class)
        private String street;
        @RequiredText(groups = CustomerAccountEdit.class)
        private String houseNumber;
        @NotNull(groups = CustomerAccountEdit.class)
        private Integer zipCode;
        @RequiredText(groups = CustomerAccountEdit.class)
        private String city;
        @RequiredText(groups = CustomerAccountEdit.class)
        private String country;
        private String registrationNumber;
    }
}
