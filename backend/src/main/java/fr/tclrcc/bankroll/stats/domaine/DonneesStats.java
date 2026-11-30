package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;

/**
 * Tout ce qu'il faut pour calculer les statistiques, sans filtre de période.
 *
 * @param dateDebut    début du suivi (parametres.dateDebut) : origine de la courbe quand aucune période n'est choisie
 * @param tickets     tous les tickets (EN_COURS compris : le périmètre les écarte)
 * @param propositions propositions du journal encore présentes
 * @param unite       unité de mise à une date donnée (SPEC §5.5)
 */
public record DonneesStats(BigDecimal capitalInitial, LocalDate dateDebut, List<MouvementBankroll> mouvements,
        List<TicketBankroll> ticketsBankroll, List<TicketStat> tickets, List<PropositionStat> propositions,
        Function<LocalDate, BigDecimal> unite) {
}
