package at.spengergasse.VAG_Diplomarbeit.service.authentication;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

@Service
public class LoginAttemptLimiter {
    private static final int IP_LIMIT = 30;
    private static final long IP_WINDOW = Duration.ofMinutes(1).toMillis();
    private static final long FAILURE_EXPIRY = Duration.ofMinutes(15).toMillis();
    private static final int MAX_KEYS = 10_000;

    private final Clock clock;
    private final Map<String, ArrayDeque<Long>> addresses = new HashMap<>();
    private final Map<String, AccountAttempts> accounts = new HashMap<>();
    private long nextCleanup;

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    // Reserve the attempt before BCrypt runs. Never hold the monitor during authentication.
    public synchronized long begin(String address, String username) {
        long now = clock.millis();
        if (now >= nextCleanup) {
            addresses.values().removeIf(times -> times.getLast() <= now - IP_WINDOW);
            accounts.values().removeIf(account -> account.expired(now));
            nextCleanup = now + IP_WINDOW;
        }

        var times = addresses.get(address);
        if (times == null) {
            if (addresses.size() >= MAX_KEYS) return 60;
            times = new ArrayDeque<>();
            addresses.put(address, times);
        }
        while (!times.isEmpty() && times.getFirst() <= now - IP_WINDOW) times.removeFirst();
        if (times.size() >= IP_LIMIT) return secondsUntil(times.getFirst() + IP_WINDOW, now);
        times.addLast(now);

        if (username == null) return 0;
        var account = accounts.get(username);
        if (account == null || account.expired(now)) {
            if (account == null && accounts.size() >= MAX_KEYS) return 60;
            account = new AccountAttempts();
            accounts.put(username, account);
        }
        if (account.inProgress) return 1;
        if (account.retryAt > now) return secondsUntil(account.retryAt, now);
        account.inProgress = true;
        return 0;
    }

    public synchronized void finish(String username, boolean failed) {
        if (username == null) return;
        var account = accounts.get(username);
        if (!failed) {
            accounts.remove(username);
            return;
        }
        account.inProgress = false;
        account.lastFailure = clock.millis();
        account.failures = Math.min(account.failures + 1, 10);
        if (account.failures >= 5) {
            int delay = Math.min(60, 2 << (account.failures - 5));
            account.retryAt = account.lastFailure + delay * 1000L;
        }
    }

    private static long secondsUntil(long deadline, long now) {
        return Math.ceilDiv(deadline - now, 1000);
    }

    private static final class AccountAttempts {
        private boolean inProgress;
        private int failures;
        private long lastFailure;
        private long retryAt;

        private boolean expired(long now) {
            return !inProgress && lastFailure <= now - FAILURE_EXPIRY;
        }
    }
}
