package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;

/**
 * Avertissement non bloquant sur une lecture.
 *
 * @param lu      valeur lue sur la capture (null si sans objet)
 * @param calcule valeur recalculée à partir des autres champs (null si sans objet)
 */
public record Avertissement(Type type, BigDecimal lu, BigDecimal calcule) {

    public enum Type {
        /** Cote totale lue et produit des cotes lues : plus de 2 % d'écart (boost ou erreur de lecture). */
        ECART_COTE_TOTALE,
        /** Gains possibles lus et mise × cote totale : plus de 2 % (et plus d'un centime) d'écart. */
        ECART_GAINS,
        /** Nombre de sélections lues différent de celui de l'en-tête. */
        NB_SELECTIONS,
        /** Plusieurs tickets sur la capture : seul le premier est lu. */
        PLUSIEURS_TICKETS
    }
}
