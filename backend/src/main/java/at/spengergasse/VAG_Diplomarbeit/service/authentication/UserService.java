package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.RegistrationNumber;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.AdminDtos;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.EmployeeDtos;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.security.PasswordGenerator;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import at.spengergasse.VAG_Diplomarbeit.service.DemoPresentation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class UserService {

    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private DemoPresentation demoPresentation;
    @Autowired private JdbcTemplate database;
    private static final long DEMO_ACCOUNT_LIMIT = 10;

    public boolean hasAccountCapacity() {
        return !demoPresentation.enabled() || userRepository.count() < DEMO_ACCOUNT_LIMIT;
    }

    private void requireAccountCapacity() {
        if (!demoPresentation.enabled()) return;
        // Alle Kontoanlagen laufen in einer Transaktion. Diese Sperre serialisiert konkurrierende Inserts.
        database.execute("LOCK TABLE registered_user IN SHARE ROW EXCLUSIVE MODE");
        if (!hasAccountCapacity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Das Demo-Limit von 10 Konten ist erreicht.");
        }
    }

    @Transactional
    public String add(User user) {
        requireAccountCapacity();
        // Encode password before saving the user
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        userRepository.save(user);
        return "Benutzer '%s' erfolgreich hinzugefügt!"
                .formatted(user.getUsername());
    }

    @Transactional
    public User add(String username, String password, String email, Set<Role> roles) {
        requireAccountCapacity();
        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(passwordEncoder.encode(password));
        newUser.setEmail(email);
        newUser.setRoles(new java.util.HashSet<>(roles));
        newUser.setUnlocked(true);
        if (roles.contains(Role.ADMIN)) {
            newUser.setRegistrationNumber(RegistrationNumber.generateAdminRegistrationNumber(username));
        } else if (roles.contains(Role.EMPLOYEE)) {
            newUser.setRegistrationNumber(RegistrationNumber.generateEmployeeRegistrationNumber(username));
        } else {
            newUser.setRegistrationNumber(RegistrationNumber.generateCustomerRegistrationNumber(username));
        }
        return userRepository.save(newUser);
    }

    @Transactional
    public User add(String username, String email, Set<Role> roles) {
        requireAccountCapacity();
        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(passwordEncoder.encode(PasswordGenerator.generatePassword()));
        newUser.setEmail(email);
        newUser.setRoles(new java.util.HashSet<>(roles));
        newUser.setUnlocked(true);
        if (roles.contains(Role.ADMIN)) {
            newUser.setRegistrationNumber(RegistrationNumber.generateAdminRegistrationNumber(username));
        } else if (roles.contains(Role.EMPLOYEE)) {
            newUser.setRegistrationNumber(RegistrationNumber.generateEmployeeRegistrationNumber(username));
        } else {
            newUser.setRegistrationNumber(RegistrationNumber.generateCustomerRegistrationNumber(username));
        }
        return userRepository.save(newUser);
    }

    public User update(String email,
                       String username) {
        return userRepository.findByUsername(username)
                .map(foundUser -> {
                    foundUser.setUsername(username);
                    foundUser.setEmail(email);
                    return userRepository.save(foundUser);
        }).orElseThrow(() -> new EntityNotFoundException("User not found"));
    }

    public Optional<User> get(Long id) {
        return userRepository.findById(id);
    }

    public List<User> getAll() {
        return userRepository.findAll();
    }

    public Optional<User> getUserByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public User update(User entity) {
        return userRepository.save(entity);
    }

    public void delete(Long id) {
        userRepository.deleteById(id);
    }

    @Transactional
    public void deleteByUsername(String username) {
        userRepository.deleteByUsername(username);
    }

    public void lockUser(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        user.setUnlocked(!user.isUnlocked());
        userRepository.save(user);
    }

    public Optional<User> getUserByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public Page<EmployeeDtos.ProfileDto> getAllEmployeeUserProfileDtos(Pageable pageable) {
        Page<User> employees = userRepository.findAllByRole(Role.EMPLOYEE, pageable);

        return employees.map(employee -> {
            EmployeeDtos.ProfileDto dto = new EmployeeDtos.ProfileDto();
            dto.setEmail(employee.getEmail());
            dto.setUsername(employee.getUsername());
            return dto;
        });
    }

    public Page<AdminDtos.ProfileDto> getAllAdminUserProfileDtos(Pageable pageable) {
        Page<User> admins = userRepository.findAllByRole(Role.ADMIN, pageable);

        return admins.map(admin -> {
            AdminDtos.ProfileDto dto = new AdminDtos.ProfileDto();
            dto.setEmail(admin.getEmail());
            dto.setUsername(admin.getUsername());
            dto.setRegistrationNumber(admin.getRegistrationNumber());
            return dto;
        });
    }

    public long countAdmins() {
        return userRepository.countByRole(Role.ADMIN);
    }

    public Optional<User> getUserByRegistrationNumber(String registrationNumber) {
        return userRepository.getUserByRegistrationNumber(registrationNumber);
    }
}
