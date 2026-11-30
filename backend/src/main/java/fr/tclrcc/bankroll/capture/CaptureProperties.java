package fr.tclrcc.bankroll.capture;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Lecture des captures (SPEC §13).
 *
 * @param commande début de la commande Tesseract (les arguments de lecture sont ajoutés par l'appli)
 * @param delai    durée maximale d'une passe, au-delà le processus est arrêté
 * @param attente  attente maximale quand une autre lecture est en cours
 */
@ConfigurationProperties("app.capture")
public record CaptureProperties(List<String> commande, Duration delai, Duration attente) {
}
