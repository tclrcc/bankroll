package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;

import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;

/** Proposition du journal vue par la comparaison théorique (SPEC §5.6). */
public record PropositionStat(LocalDate date, String statutProposition, BigDecimal cote, ResultatProposition resultat) {
}
