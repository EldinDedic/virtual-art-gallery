package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.security.CustomUserDetails;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    @Autowired
    private UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Optional<User> user = userRepository.findByUsername(username);

        return user.map(CustomUserDetails::new).orElseThrow(() ->
                        new UsernameNotFoundException("User not found: " + username));
    }
}
