package fr.tclrcc.bankroll;

import org.springframework.boot.SpringApplication;

/**
 * Lancement local sans Docker Compose : {@code ./mvnw spring-boot:test-run}
 * (Postgres jetable via Testcontainers ; APP_USER, APP_PASSWORD_HASH, APP_REMEMBER_ME_KEY à exporter).
 */
public class TestBankrollApplication {

    public static void main(String[] args) {
        SpringApplication.from(BankrollApplication::main).with(TestcontainersConfig.class).run(args);
    }
}
