package fr.tclrcc.bankroll.stats.domaine;

import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;

/**
 * Sélection vue par les statistiques (champs de la sélection, snapshot de la proposition compris).
 *
 * @param liee      vrai si la sélection est liée à une proposition du journal (origine SKILL) ; sinon « Perso »
 * @param remplacant variante « ou son remplaçant » (familles Buteur et Décisif, SPEC §4.4)
 */
public record SelectionStat(String sport, String famille, String marche, ResultatSelection resultat, boolean liee,
        String statutProposition, String niveauPari, String versionSkill, boolean remplacant) {
}
