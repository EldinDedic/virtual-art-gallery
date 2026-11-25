package at.spengergasse.VAG_Diplomarbeit.dto.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

public class CustomerDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class RegistrationDto {
        private String email;
        private String username;
        private String password;
        private String firstname;
        private String lastname;
        private LocalDate birthdate;
        private String phoneNumber;
        private String street;
        private String houseNumber;
        private Integer zipCode;
        private String city;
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
        private String registrationNumber;
    }
}
