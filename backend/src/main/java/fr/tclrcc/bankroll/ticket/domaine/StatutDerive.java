package fr.tclrcc.bankroll.ticket.domaine;

import java.util.List;

/** Statut d'un ticket dérivé des résultats de ses sélections (SPEC §5.2). */
public final class StatutDerive {

    private StatutDerive() {
    }

    /**
     * Recalcule le statut, sauf s'il a été posé à la main à CASH_OUT ou ANNULE : ces deux statuts ne sortent
     * jamais de la dérivation, leur présence suffit donc à savoir qu'ils sont manuels.
     *
     * @param actuel statut courant du ticket (null pour un ticket neuf)
     */
    public static StatutTicket deriver(StatutTicket actuel, List<ResultatSelection> resultats) {
        if (actuel != null && actuel.estManuel()) {
            return actuel;
        }
        return depuisSelections(resultats);
    }

    /** Statut issu des seules sélections, sans tenir compte d'un statut manuel. */
    public static StatutTicket depuisSelections(List<ResultatSelection> resultats) {
        if (resultats == null || resultats.isEmpty()) {
            throw new IllegalArgumentException("Un ticket a au moins une sélection");
        }
        if (resultats.contains(ResultatSelection.PERDU)) {
            return StatutTicket.PERDU;
        }
        if (resultats.contains(ResultatSelection.EN_ATTENTE)) {
            return StatutTicket.EN_COURS;
        }
        if (resultats.stream().allMatch(ResultatSelection.ANNULE::equals)) {
            return StatutTicket.REMBOURSE;
        }
        return StatutTicket.GAGNE;
    }
}
