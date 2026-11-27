package fr.tclrcc.bankroll.commun.domaine;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

/**
 * Journée de jeu (SPEC §3) : de 06:00 à 05:59 le lendemain, heure de Paris.
 * Le calcul se fait sur l'heure locale (et non « instant − 6 h ») pour rester juste les nuits de changement d'heure.
 */
public final class JourneeDeJeu {

    public static final LocalTime DEBUT = LocalTime.of(6, 0);

    private JourneeDeJeu() {
    }

    public static LocalDate de(Instant instant) {
        LocalDateTime local = LocalDateTime.ofInstant(Objects.requireNonNull(instant, "instant"), Fuseau.PARIS);
        return local.toLocalTime().isBefore(DEBUT) ? local.toLocalDate().minusDays(1) : local.toLocalDate();
    }

    /** Premier instant de la journée de jeu (inclus). */
    public static Instant debut(LocalDate journee) {
        return journee.atTime(DEBUT).atZone(Fuseau.PARIS).toInstant();
    }

    /** Premier instant de la journée de jeu suivante (exclu). */
    public static Instant fin(LocalDate journee) {
        return debut(journee.plusDays(1));
    }

    /** Lundi de la semaine (lundi → dimanche) qui contient la journée. */
    public static LocalDate lundiDeLaSemaine(LocalDate journee) {
        return journee.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static LocalDate premierDuMois(LocalDate journee) {
        return journee.withDayOfMonth(1);
    }
}
