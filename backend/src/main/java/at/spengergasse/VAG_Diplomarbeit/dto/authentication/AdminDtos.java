package at.spengergasse.VAG_Diplomarbeit.dto.authentication;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

public class AdminDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class CreationDto {
        private String email;
        private String username;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class ProfileDto {
        private String email;
        private String username;
        private String registrationNumber;
    }
}
