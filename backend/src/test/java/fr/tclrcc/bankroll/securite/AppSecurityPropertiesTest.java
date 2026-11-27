package fr.tclrcc.bankroll.securite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class AppSecurityPropertiesTest {

    private static final String HASH = "$2y$10$ZVvqS.PhXP/Wet1.LFMDNePw7r.cpI.QQSzRGkRcNWCj3QzbL3PUK";
    private static final String KEY = "cle-de-test-remember-me-au-moins-32-caracteres";

    @Test
    void configurationValideAcceptee() {
        var props = props("tony", HASH, KEY);
        assertThat(props.user()).isEqualTo("tony");
    }

    @Test
    void utilisateurVideRefuse() {
        assertThatThrownBy(() -> props(" ", HASH, KEY)).hasMessageContaining("APP_USER");
    }

    @Test
    void hashNonBcryptRefuseSansRecopierLaValeur() {
        assertThatThrownBy(() -> props("tony", "motdepasse-en-clair", KEY))
                .hasMessageContaining("APP_PASSWORD_HASH")
                .message().doesNotContain("motdepasse-en-clair");
    }

    @Test
    void cleRememberMeTropCourteRefuseeSansRecopierLaValeur() {
        assertThatThrownBy(() -> props("tony", HASH, "courte"))
                .hasMessageContaining("APP_REMEMBER_ME_KEY")
                .message().doesNotContain("courte");
    }

    @Test
    void toStringNExposeNiHashNiCle() {
        assertThat(props("tony", HASH, KEY).toString()).doesNotContain(HASH).doesNotContain(KEY);
    }

    private static AppSecurityProperties props(String user, String hash, String key) {
        return new AppSecurityProperties(user, hash, key, true, Duration.ofDays(30), 5, Duration.ofMinutes(15));
    }
}
