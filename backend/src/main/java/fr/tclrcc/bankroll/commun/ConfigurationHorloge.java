package fr.tclrcc.bankroll.commun;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ConfigurationHorloge {

    @Bean
    Clock horloge() {
        return Clock.systemUTC();
    }
}
