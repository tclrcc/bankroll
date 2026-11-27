package fr.tclrcc.bankroll.importjournal.domaine;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Plage horaire quotidienne, bornes incluses, qui peut passer minuit : 10:00 → 01:00 couvre 10:00-23:59, 00:00-01:00
 * (SPEC §7 : « toutes les 30 min de 10h à 01h »). Début = fin : toute la journée.
 */
public record FenetreHoraire(LocalTime debut, LocalTime fin) {

    public FenetreHoraire {
        Objects.requireNonNull(debut, "debut");
        Objects.requireNonNull(fin, "fin");
    }

    public boolean contient(LocalTime heure) {
        if (debut.equals(fin)) {
            return true;
        }
        if (debut.isBefore(fin)) {
            return !heure.isBefore(debut) && !heure.isAfter(fin);
        }
        return !heure.isBefore(debut) || !heure.isAfter(fin);
    }
}
