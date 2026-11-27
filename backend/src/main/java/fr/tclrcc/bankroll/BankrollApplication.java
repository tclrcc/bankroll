package fr.tclrcc.bankroll;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BankrollApplication {

    public static void main(String[] args) {
        SpringApplication.run(BankrollApplication.class, args);
    }
}
