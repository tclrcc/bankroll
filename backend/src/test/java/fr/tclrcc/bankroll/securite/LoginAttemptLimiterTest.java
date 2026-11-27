package fr.tclrcc.bankroll.securite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    private static final String IP = "203.0.113.7";

    private MutableClock clock;
    private LoginAttemptLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-11-27T20:00:00Z"));
        limiter = new LoginAttemptLimiter(5, Duration.ofMinutes(15), clock);
    }

    @Test
    void quatreEchecsNeBloquentPas() {
        fail(4);
        assertThat(limiter.blockedFor(IP)).isEmpty();
    }

    @Test
    void cinqEchecsBloquentQuinzeMinutesDepuisLePremier() {
        fail(1);
        clock.advance(Duration.ofMinutes(5));
        fail(4);

        assertThat(limiter.blockedFor(IP)).contains(Duration.ofMinutes(10));
    }

    @Test
    void fenetreGlissanteLeBlocageSeLeveQuandLePremierEchecExpire() {
        fail(1);
        clock.advance(Duration.ofMinutes(5));
        fail(4);

        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.blockedFor(IP)).isEmpty();

        fail(1);
        assertThat(limiter.blockedFor(IP)).isPresent();
    }

    @Test
    void lesEchecsExpiresNeComptentPlus() {
        fail(4);
        clock.advance(Duration.ofMinutes(16));
        fail(4);
        assertThat(limiter.blockedFor(IP)).isEmpty();
    }

    @Test
    void uneConnexionReussieRemetAZero() {
        fail(4);
        limiter.reset(IP);
        fail(4);
        assertThat(limiter.blockedFor(IP)).isEmpty();
    }

    @Test
    void lesIpSontIndependantes() {
        fail(5);
        assertThat(limiter.blockedFor(IP)).isPresent();
        assertThat(limiter.blockedFor("198.51.100.1")).isEmpty();
    }

    @Test
    void maxFailuresDoitEtrePositif() {
        assertThatThrownBy(() -> new LoginAttemptLimiter(0, Duration.ofMinutes(15), clock))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(IP);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
