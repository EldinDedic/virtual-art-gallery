package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Employee;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.EmployeeDtos;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.EmployeeRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class EmployeeService {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private UserRepository userRepository;

    public String add(Employee employee) {
        employeeRepository.save(employee);
        return "Mitabeiter '%s %s' erfolgreich hinzugefügt!".formatted(employee.getFirstname(), employee.getLastname());
    }

    public Employee add(User user, String firstname, String lastname, String phoneNumber) {
        Employee newEmployee = new Employee();
        newEmployee.setFirstname(firstname);
        newEmployee.setLastname(lastname);
        newEmployee.setPhoneNumber(phoneNumber);
        Employee savedEmployee = employeeRepository.save(newEmployee);
        savedEmployee.setUser(user);
        System.out.println("Mitarbeiter '%s %s' erfolgreich hinzugefügt!".formatted(firstname, lastname));
        return employeeRepository.save(savedEmployee);
    }

    public long count() {
        return employeeRepository.count();
    }

    public Page<EmployeeDtos.ProfileDto> getAllEmployeeProfileDtos(Pageable pageable) {
        Page<Employee> employees = employeeRepository.findAll(pageable);

        return employees.map(employee -> {
            EmployeeDtos.ProfileDto dto = new EmployeeDtos.ProfileDto();
            dto.setFirstname(employee.getFirstname());
            dto.setLastname(employee.getLastname());
            dto.setPhoneNumber(employee.getPhoneNumber());

            if (employee.getUser() != null) {
                dto.setEmail(employee.getUser().getEmail());
                dto.setUsername(employee.getUser().getUsername());
                dto.setRegistrationNumber(employee.getUser().getRegistrationNumber());
            }
            return dto;
        });
    }

    public void setEmployeeUser(Employee employee, User user) {
        Optional<Employee> savedEmployee = employeeRepository.findById(employee.getId());
        savedEmployee.ifPresent(e -> {
            e.setUser(user);
            employeeRepository.save(e);
        });
    }

    @Transactional
    public void deleteEmployeeByRegistrationNumber(String registrationNumber) {
        userRepository.getUserByRegistrationNumber(registrationNumber)
                .ifPresent(foundUser -> employeeRepository.deleteEmployeeByUserId(foundUser.getId()));
    }

    public Optional<Employee> getEmployeeByRegistrationNumber(String registrationNumber) {
        return userRepository.getUserByRegistrationNumber(registrationNumber)
                .flatMap(foundUser -> employeeRepository.findByUserId(foundUser.getId()));
    }

    public Employee update(Long userId, String firstname, String lastname, String phoneNumber) {
        return employeeRepository.findByUserId(userId)
                .map(foundEmployee -> {
                    foundEmployee.setFirstname(firstname);
                    foundEmployee.setLastname(lastname);
                    foundEmployee.setPhoneNumber(phoneNumber);
                    return employeeRepository.save(foundEmployee);
                })
                .orElseThrow(() -> new EntityNotFoundException("Employee not found"));
    }

    public Employee update(String registrationNumber, String firstname, String lastname, String phoneNumber) {
        Optional<User> foundUser = userRepository.getUserByRegistrationNumber(registrationNumber);
        if (foundUser.isPresent()) {
            return employeeRepository.findByUserId(foundUser.get().getId())
                    .map(foundEmployee -> {
                        foundEmployee.setFirstname(firstname);
                        foundEmployee.setLastname(lastname);
                        foundEmployee.setPhoneNumber(phoneNumber);
                        return employeeRepository.save(foundEmployee);
                    })
                    .orElseThrow(() -> new EntityNotFoundException("Employee not found"));
        } else {
            throw new EntityNotFoundException("User not found");
        }
    }
}
