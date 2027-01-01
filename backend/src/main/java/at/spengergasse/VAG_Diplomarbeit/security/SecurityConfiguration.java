package at.spengergasse.VAG_Diplomarbeit.security;

import at.spengergasse.VAG_Diplomarbeit.service.authentication.CustomUserDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

@Configuration
public class SecurityConfiguration {
    private final CustomUserDetailsService users;

    public SecurityConfiguration(CustomUserDetailsService users) {
        this.users = users;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationProvider authenticationProvider() {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http, JwtAuthenticationFilter jwt) throws Exception {
        var customerOnly = AuthorizationManagers.allOf(
                AuthorityAuthorizationManager.<RequestAuthorizationContext>hasRole("CUSTOMER"),
                AuthorizationManagers.not(AuthorityAuthorizationManager.hasAnyRole("ADMIN", "EMPLOYEE")));
        var publicRatingWriter = AuthorizationManagers.anyOf(AuthenticatedAuthorizationManager.anonymous(), customerOnly);
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.PUT, "/api/public/artworks/*/rating").access(publicRatingWriter)
                        .requestMatchers("/api/public/**", "/vag-assets/**", "/error").permitAll()
                        .requestMatchers("/api/orders", "/api/orders/**").access(customerOnly)
                        .requestMatchers("/api/customer/wall", "/api/customer/artwork-interactions",
                                "/api/customer/artwork-interactions/**").access(customerOnly)
                        .requestMatchers("/api/admin/artworks/*/details").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/staff/orders/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/staff/orders/*/items/*/*").hasRole("EMPLOYEE")
                        .requestMatchers("/api/staff/**", "/api/admin/artists", "/api/admin/artists/**",
                                "/api/admin/artworks", "/api/admin/artworks/**", "/api/admin/newsletters",
                                "/api/admin/newsletters/**").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/me", "/api/profile", "/api/profile/password", "/api/logout").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) ->
                        response.sendError(401)))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwt, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
