package at.spengergasse.VAG_Diplomarbeit.service.authentication;


import at.spengergasse.VAG_Diplomarbeit.domain.Address;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.CustomerDtos;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.service.AddressService;
import at.spengergasse.VAG_Diplomarbeit.service.CustomerWallService;
import at.spengergasse.VAG_Diplomarbeit.service.OrderService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

@Service
public class CustomerService {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AddressService addressService;

    @Autowired
    private OrderService orders;

    @Autowired
    private CustomerWallService walls;

    public String add(Customer customer) {
        customerRepository.save(customer);
        return "Kunde '%s %s' erfolgreich hinzugefügt!".formatted(customer.getFirstname(), customer.getLastname());
    }

    public Customer add(String firstname, String lastname, LocalDate birthdate, String phoneNumber, Address address, User user) {
        Customer newCustomer = new Customer();
        newCustomer.setFirstname(firstname);
        newCustomer.setLastname(lastname);
        newCustomer.setBirthdate(birthdate);
        newCustomer.setPhoneNumber(phoneNumber);
        newCustomer.setUser(user);
        newCustomer.setAddress(address);
        return customerRepository.save(newCustomer);
    }

    public Customer update(Long userId,
                       String firstname,
                       String lastname,
                       LocalDate birthdate,
                       String phoneNumber,
                       Long addressId) {
        return customerRepository.findByUserId(userId)
                .map(foundCustomer -> {
                    foundCustomer.setFirstname(firstname);
                    foundCustomer.setLastname(lastname);
                    foundCustomer.setBirthdate(birthdate);
                    foundCustomer.setPhoneNumber(phoneNumber);
                    addressService.findById(addressId).ifPresentOrElse(foundCustomer::setAddress, () -> foundCustomer.setAddress(null));
                    return customerRepository.save(foundCustomer);
                })
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));
    }

    public Customer update(Long userId,
                           String firstname,
                           String lastname,
                           LocalDate birthdate,
                           String phoneNumber) {
        return customerRepository.findByUserId(userId)
                .map(foundCustomer -> {
                    foundCustomer.setFirstname(firstname);
                    foundCustomer.setLastname(lastname);
                    foundCustomer.setBirthdate(birthdate);
                    foundCustomer.setPhoneNumber(phoneNumber);
                    return customerRepository.save(foundCustomer);
                })
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));
    }

    public Address updateAddress(CustomerDtos.ProfileDto customerProfileDto) {
        Customer customer = getCustomerByRegistrationNumber(customerProfileDto.getRegistrationNumber())
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));

        Address address = customer.getAddress();
        if (address == null) {
            throw new EntityNotFoundException("Address not found for customer");
        }

        address.setStreet(customerProfileDto.getStreet());
        address.setHouseNumber(customerProfileDto.getHouseNumber());
        address.setZipCode(customerProfileDto.getZipCode());
        address.setCity(customerProfileDto.getCity());
        address.setCountry(customerProfileDto.getCountry());

        return addressService.save(address);
    }

    @Transactional
    public void deleteCustomerByUserId(long userId) {
        // Use the same customer lock as checkout to prevent a concurrent purchase during deletion.
        customerRepository.findLockedByUserId(userId).ifPresent(customer -> {
            orders.requireNoOrderHistory(customer.getId());
            walls.deleteForLockedCustomer(customer.getId());
            customerRepository.delete(customer);
        });
    }

    public long count() {
        return customerRepository.count();
    }

    public Page<CustomerDtos.ProfileDto> getAllCustomerProfileDtos(Pageable pageable) {
        Page<Customer> customers = customerRepository.findAll(pageable);

        return customers.map(customer -> {
            CustomerDtos.ProfileDto dto = new CustomerDtos.ProfileDto();
            dto.setFirstname(customer.getFirstname());
            dto.setLastname(customer.getLastname());
            dto.setBirthdate(customer.getBirthdate());
            dto.setPhoneNumber(customer.getPhoneNumber());
            if (customer.getAddress() != null) {
                dto.setStreet(customer.getAddress().getStreet());
                dto.setHouseNumber(customer.getAddress().getHouseNumber());
                dto.setZipCode(customer.getAddress().getZipCode());
                dto.setCity(customer.getAddress().getCity());
                dto.setCountry(customer.getAddress().getCountry());
            }

            if (customer.getUser() != null) {
                dto.setEmail(customer.getUser().getEmail());
                dto.setUsername(customer.getUser().getUsername());
                dto.setRegistrationNumber(customer.getUser().getRegistrationNumber());
            }
            return dto;
        });
    }

    public void setCustomerUser(Customer customer, User user) {
        Optional<Customer> savedCustomer = customerRepository.findById(customer.getId());
        savedCustomer.ifPresent(c -> {
            c.setUser(user);
            customerRepository.save(c);
        });
    }

    public void setCustomerAddress(Customer customer, Address customerAddress) {
        Optional<Customer> savedCustomer = customerRepository.findById(customer.getId());
        savedCustomer.ifPresent(c -> {
            c.setAddress(customerAddress);
            customerRepository.save(c);
        });
    }

    public Optional<Customer> getCustomerByUserId(Long userId) {
        return customerRepository.findByUserId(userId);
    }

    public Optional<Customer> getCustomerByRegistrationNumber(String registrationNumber) {
        return userRepository.getUserByRegistrationNumber(registrationNumber)
                .flatMap(foundUser -> customerRepository.findByUserId(foundUser.getId()));
    }

    public Customer update(CustomerDtos.ProfileDto customerProfileDto) {
        return userRepository.getUserByRegistrationNumber(customerProfileDto.getRegistrationNumber())
                .flatMap(foundUser -> customerRepository.findByUserId(foundUser.getId()))
                .map(foundCustomer -> {
                    foundCustomer.setFirstname(customerProfileDto.getFirstname());
                    foundCustomer.setLastname(customerProfileDto.getLastname());
                    foundCustomer.setPhoneNumber(customerProfileDto.getPhoneNumber());
                    foundCustomer.setBirthdate(customerProfileDto.getBirthdate());

                    if (foundCustomer.getAddress() != null) {
                        updateAddress(customerProfileDto);
                    } else if (customerProfileDto.getStreet() != null || customerProfileDto.getHouseNumber() != null
                            || customerProfileDto.getZipCode() != null || customerProfileDto.getCity() != null
                            || customerProfileDto.getCountry() != null) {
                        foundCustomer.setAddress(addressService.add(customerProfileDto.getStreet(),
                                customerProfileDto.getHouseNumber(), customerProfileDto.getZipCode(),
                                customerProfileDto.getCity(), customerProfileDto.getCountry()));
                    }
                    return customerRepository.save(foundCustomer);
                }).orElseThrow(() -> new EntityNotFoundException("Customer not found"));
    }
}
