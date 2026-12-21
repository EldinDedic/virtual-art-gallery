package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.OrderPosition;
import at.spengergasse.VAG_Diplomarbeit.dto.order.OrderDtos.QrPurpose;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;

@Service
public class OrderQrService {
    private static final long PROOF_LIFETIME_SECONDS = 600;
    private final byte[] qrKey;
    private final byte[] proofKey = new SecureRandom().generateSeed(32);
    private final Clock clock;
    private final boolean simulationAllowed;

    public OrderQrService(@Value("${vag.security.jwt.secret-base64:}") String secret,
                          @Value("${vag.checkout.demo-enabled:false}") boolean demo,
                          Environment environment, Clock clock) {
        this.clock = clock;
        simulationAllowed = demo && environment.acceptsProfiles(
                Profiles.of("(local | demo | test) & !prod & !production"));
        // Derive a separate application key. An unconfigured test context has no persistent orders.
        byte[] root = secret.isBlank() ? new SecureRandom().generateSeed(32) : Base64.getDecoder().decode(secret);
        qrKey = mac(root, "VAG/order-qr/v1");
    }

    public boolean simulationAllowed() {
        return simulationAllowed;
    }

    public String token(OrderPosition line, QrPurpose purpose) {
        var order = line.getOrderEntity();
        String binding = purpose + ":" + order.getCustomer().getId() + ":" + order.getOrderId() + ":"
                + line.getOrderPositionId() + ":" + line.getArtwork().getId() + ":" + order.getCheckoutRequestId();
        return "VAG1." + encode(mac(qrKey, binding));
    }

    public String verifyScan(String expected, String scanned, String employee, long positionId) {
        if (scanned == null) {
            if (!simulationAllowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        } else if (!matches(expected, scanned)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "QR-Code ungültig oder bereits verwendet.");
        }
        long expires = clock.instant().getEpochSecond() + PROOF_LIFETIME_SECONDS;
        return proof(expected, employee, positionId, expires);
    }

    public void requireProof(String expected, String employee, long positionId, String proof) {
        if (proof != null && proof.matches("[0-9]{1,12}\\.[A-Za-z0-9_-]{43}")) {
            long expires = Long.parseLong(proof.substring(0, proof.indexOf('.')));
            if (expires > clock.instant().getEpochSecond() && matches(proof(expected, employee, positionId, expires), proof)) {
                return;
            }
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "QR-Code bitte erneut scannen.");
    }

    private String proof(String token, String employee, long positionId, long expires) {
        return expires + "." + encode(mac(proofKey, expires + ":" + positionId + ":" + token + ":" + employee));
    }

    private static boolean matches(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] mac(byte[] key, String input) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("QR-Prüfung nicht verfügbar.", ex);
        }
    }
}
