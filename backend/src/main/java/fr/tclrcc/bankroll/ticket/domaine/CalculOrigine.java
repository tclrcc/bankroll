package fr.tclrcc.bankroll.ticket.domaine;

import java.util.List;

/** Origine d'un ticket (SPEC §3, §4.3). */
public final class CalculOrigine {

    private CalculOrigine() {
    }

    /**
     * @param liees pour chaque sélection, vrai si elle est liée à une proposition
     * @return SKILL si toutes sont liées, PERSO si aucune, MIXTE sinon
     */
    public static Origine calculer(List<Boolean> liees) {
        if (liees == null || liees.isEmpty()) {
            throw new IllegalArgumentException("Un ticket a au moins une sélection");
        }
        long nbLiees = liees.stream().filter(Boolean.TRUE::equals).count();
        if (nbLiees == liees.size()) {
            return Origine.SKILL;
        }
        return nbLiees == 0 ? Origine.PERSO : Origine.MIXTE;
    }
}
