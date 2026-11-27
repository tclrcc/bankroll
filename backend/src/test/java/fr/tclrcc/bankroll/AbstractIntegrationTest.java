package fr.tclrcc.bankroll;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Base des tests d'intégration : application complète sur un port aléatoire, Postgres 17 (Testcontainers),
 * configuration de sécurité identique à la production (cookies Secure compris).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.security.user=" + AbstractIntegrationTest.USER,
        "app.security.password-hash=$2y$10$ZVvqS.PhXP/Wet1.LFMDNePw7r.cpI.QQSzRGkRcNWCj3QzbL3PUK",
        "app.security.remember-me-key=cle-de-test-remember-me-au-moins-32-caracteres",
        "app.security.cookie-secure=true",
        "app.journal.sync.enabled=false"
})
@Import(TestcontainersConfig.class)
public abstract class AbstractIntegrationTest {

    protected static final String USER = "tony";
    /** Mot de passe correspondant au hash BCrypt ci-dessus. */
    protected static final String PASSWORD = "mot-de-passe-de-test";

    @LocalServerPort
    protected int port;

    protected TestHttpClient client(String clientIp) {
        return new TestHttpClient("http://localhost:" + port, clientIp);
    }
}
