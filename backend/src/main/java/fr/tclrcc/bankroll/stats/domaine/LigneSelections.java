package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;

/**
 * Bilan par valeur d'une dimension de sélection (famille, sport, version de skill, niveau de pari).
 *
 * @param tauxReussite {@code nbGagnees / (nbGagnees + nbPerdues)} (ratio) ; les annulées sont exclues
 * @param simples      bilan des seuls tickets simples portant sur cette valeur : le gain d'un combiné ne se répartit
 *                     pas entre ses sélections
 */
public record LigneSelections(String cle, int nbGagnees, int nbPerdues, int nbAnnulees, BigDecimal tauxReussite,
        LigneTickets simples) {
}
