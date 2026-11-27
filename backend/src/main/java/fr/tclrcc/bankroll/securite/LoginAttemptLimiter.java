package fr.tclrcc.bankroll.securite;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite les échecs de connexion : au plus {@code maxFailures} échecs par clé (IP)
 * sur une fenêtre glissante de {@code window}. Java pur, sans Spring, en mémoire.
 */
public final class LoginAttemptLimiter {

    /** Au-delà, les clés dont tous les échecs sont expirés sont purgées. */
    private static final int PURGE_THRESHOLD = 10_000;

    private final int maxFailures;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(int maxFailures, Duration window, Clock clock) {
        if (maxFailures <= 0) {
            throw new IllegalArgumentException("maxFailures doit être > 0");
        }
        this.maxFailures = maxFailures;
        this.window = Objects.requireNonNull(window);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * @return la durée restante de blocage si la clé a atteint le nombre maximal d'échecs, sinon vide
     */
    public Optional<Duration> blockedFor(String key) {
        Instant now = clock.instant();
        Deque<Instant> attempts = failures.get(key);
        if (attempts == null) {
            return Optional.empty();
        }
        synchronized (attempts) {
            prune(attempts, now);
            if (attempts.size() < maxFailures) {
                return Optional.empty();
            }
            Instant unblockedAt = attempts.peekFirst().plus(window);
            return Optional.of(Duration.between(now, unblockedAt));
        }
    }

    public void recordFailure(String key) {
        Instant now = clock.instant();
        if (failures.size() > PURGE_THRESHOLD) {
            purgeExpired(now);
        }
        Deque<Instant> attempts = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (attempts) {
            prune(attempts, now);
            attempts.addLast(now);
            while (attempts.size() > maxFailures) {
                attempts.removeFirst();
            }
        }
    }

    public void reset(String key) {
        failures.remove(key);
    }

    private void prune(Deque<Instant> attempts, Instant now) {
        Instant limit = now.minus(window);
        while (!attempts.isEmpty() && !attempts.peekFirst().isAfter(limit)) {
            attempts.removeFirst();
        }
    }

    private void purgeExpired(Instant now) {
        failures.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                prune(entry.getValue(), now);
                return entry.getValue().isEmpty();
            }
        });
    }
}
