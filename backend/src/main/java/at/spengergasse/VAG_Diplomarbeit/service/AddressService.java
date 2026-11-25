package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.repository.AddressRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AddressService {

    @Autowired
    private AddressRepository addressRepository;

    public Address save(Address address) {
        return addressRepository.save(address);
    }

    public Optional<Address> findById(Long id) {
        return addressRepository.findById(id);
    }

    public Address add(String street, String houseNumber, Integer zipCode, String city, String country) {
        Address newAddress = new Address();
        newAddress.setStreet(street);
        newAddress.setHouseNumber(houseNumber);
        newAddress.setZipCode(zipCode);
        newAddress.setCity(city);
        newAddress.setCountry(country);
        System.out.println("Addresse '%s %s' erfolgreich hinzugefügt!".formatted(street, houseNumber));
        return addressRepository.save(newAddress);
    }
}
