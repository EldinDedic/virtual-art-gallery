package at.spengergasse.VAG_Diplomarbeit.domain;


import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Entity
@Table(name = "address")
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class Address {

        @Id
        @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "idgenerator")
        @SequenceGenerator(name = "idgenerator",
                initialValue = 1000,
                sequenceName = "address_seq",
                allocationSize = 1)
        @Column(name = "address_id")
        private Long addressId;

        private String street;

        @Column(name = "house_number")
        private String houseNumber;

        @Column(name = "zip_code")
        private Integer zipCode;

        private String city;

        private String country;

        @OneToMany (mappedBy = "address")
        private List<Customer> customers;

        @OneToMany (mappedBy = "address")
        private List<Artist> artists;


}
