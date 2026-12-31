package at.spengergasse.VAG_Diplomarbeit.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

@Component
public class LoginClientAddress {
    private final String trustedProxy;

    public LoginClientAddress(@Value("${vag.security.login.trusted-proxy:}") String trustedProxy) {
        this.trustedProxy = trustedProxy;
    }

    public String resolve(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (trustedProxy.isBlank() || forwarded == null) return peer;

        // Nginx replaces the header. The development proxy appends its own client address.
        String client = forwarded.substring(forwarded.lastIndexOf(',') + 1).strip();
        if (!client.matches("[0-9.]{7,15}|[0-9a-fA-F:.]{0,43}:[0-9a-fA-F:.]*") || client.length() > 45) {
            return peer;
        }
        try {
            boolean trusted = Arrays.stream(InetAddress.getAllByName(trustedProxy))
                    .anyMatch(address -> address.getHostAddress().equals(peer));
            return trusted ? client : peer;
        } catch (UnknownHostException ignored) {
            return peer;
        }
    }
}
