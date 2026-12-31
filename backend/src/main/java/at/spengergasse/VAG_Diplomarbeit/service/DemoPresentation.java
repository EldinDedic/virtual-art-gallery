package at.spengergasse.VAG_Diplomarbeit.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class DemoPresentation {
    private final boolean enabled;
    private final List<DemoAccount> accounts;

    public DemoPresentation(Environment environment,
                            @Value("${vag.checkout.demo-enabled:false}") boolean demo,
                            @Value("${VAG_DEMO_ADMIN_PASSWORD:}") String adminPassword,
                            @Value("${VAG_DEMO_EMPLOYEE_PASSWORD:}") String employeePassword,
                            @Value("${VAG_DEMO_CUSTOMER_PASSWORD:}") String customerPassword) {
        enabled = demo && environment.acceptsProfiles(Profiles.of("(local | demo) & !prod & !production"));
        var configured = new ArrayList<DemoAccount>();
        if (enabled) {
            addAccount(configured, "Admin", "admin", adminPassword);
            addAccount(configured, "Employee", "employee", employeePassword);
            addAccount(configured, "Customer", "customer", customerPassword);
        }
        accounts = List.copyOf(configured);
    }

    private static void addAccount(List<DemoAccount> accounts, String role, String username, String password) {
        if (!password.isBlank()) accounts.add(new DemoAccount(role, username, password));
    }

    public boolean enabled() {
        return enabled;
    }

    public AccessPolicy accessPolicy(boolean accountSlotAvailable) {
        return new AccessPolicy(!enabled || accountSlotAvailable, accounts);
    }

    public record DemoAccount(String role, String username, String password) {}
    public record AccessPolicy(boolean registrationAllowed, List<DemoAccount> accounts) {}
}
