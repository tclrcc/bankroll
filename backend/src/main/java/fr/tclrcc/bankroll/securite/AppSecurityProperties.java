package fr.tclrcc.bankroll.securite;

import java.time.Duration;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration de la sécurité, alimentée par les variables d'environnement
 * {@code APP_USER}, {@code APP_PASSWORD_HASH}, {@code APP_REMEMBER_ME_KEY}, {@code APP_COOKIE_SECURE}.
 * <p>
 * La validation est faite à la main (et non par Bean Validation) pour que les messages
 * d'erreur au démarrage ne recopient jamais la valeur fautive dans les logs.
 */
@ConfigurationProperties("app.security")
public record AppSecurityProperties(
        String user,
        String passwordHash,
        String rememberMeKey,
        boolean cookieSecure,
        Duration rememberMeValidity,
        int loginMaxFailures,
        Duration loginFailureWindow) {

    private static final Pattern BCRYPT = Pattern.compile("^\\$2[aby]?\\$\\d{2}\\$[./A-Za-z0-9]{53}$");
    static final int REMEMBER_ME_KEY_MIN_LENGTH = 32;

    public AppSecurityProperties {
        require(user != null && !user.isBlank(), "APP_USER est vide.");
        require(passwordHash != null && BCRYPT.matcher(passwordHash).matches(),
                "APP_PASSWORD_HASH absent ou pas au format BCrypt (voir infra/hash-password.sh).");
        require(rememberMeKey != null && rememberMeKey.length() >= REMEMBER_ME_KEY_MIN_LENGTH,
                "APP_REMEMBER_ME_KEY absent ou trop court (32 caractères minimum, ex. openssl rand -base64 48).");
        require(rememberMeValidity != null && rememberMeValidity.isPositive(), "app.security.remember-me-validity invalide.");
        require(loginMaxFailures > 0, "app.security.login-max-failures doit être > 0.");
        require(loginFailureWindow != null && loginFailureWindow.isPositive(), "app.security.login-failure-window invalide.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    /** Évite d'exposer le hash et la clé si l'objet est journalisé. */
    @Override
    public String toString() {
        return "AppSecurityProperties[user=" + user + ", cookieSecure=" + cookieSecure
                + ", rememberMeValidity=" + rememberMeValidity + ", loginMaxFailures=" + loginMaxFailures
                + ", loginFailureWindow=" + loginFailureWindow + "]";
    }
}
