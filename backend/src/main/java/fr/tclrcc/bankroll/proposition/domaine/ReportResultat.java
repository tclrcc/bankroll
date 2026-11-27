package fr.tclrcc.bankroll.proposition.domaine;

import java.util.Objects;
import java.util.Optional;

import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;

/**
 * Report du résultat d'une proposition vers une sélection liée (SPEC §7).
 * Le résultat s'applique si la sélection est EN_ATTENTE ou si son résultat vient déjà de l'import (le journal peut
 * corriger sa propre erreur). Une modification manuelle ({@code resultatImporte = false}) n'est jamais écrasée.
 */
public final class ReportResultat {

    private ReportResultat() {
    }

    /**
     * @return le résultat à poser sur la sélection (avec {@code resultatImporte = true}), ou vide s'il n'y a rien à
     *         changer
     */
    public static Optional<ResultatSelection> aAppliquer(ResultatSelection actuel, boolean resultatImporte,
            ResultatProposition proposition) {
        Objects.requireNonNull(actuel, "actuel");
        Objects.requireNonNull(proposition, "proposition");
        if (proposition == ResultatProposition.EN_ATTENTE) {
            return Optional.empty();
        }
        if (actuel != ResultatSelection.EN_ATTENTE && !resultatImporte) {
            return Optional.empty();
        }
        ResultatSelection cible = switch (proposition) {
            case GAGNE -> ResultatSelection.GAGNE;
            case PERDU -> ResultatSelection.PERDU;
            case REMBOURSE -> ResultatSelection.ANNULE;
            case EN_ATTENTE -> throw new IllegalStateException("inatteignable");
        };
        return cible == actuel ? Optional.empty() : Optional.of(cible);
    }
}
