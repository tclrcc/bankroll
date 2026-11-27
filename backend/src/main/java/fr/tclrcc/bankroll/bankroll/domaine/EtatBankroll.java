package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;

/** Photographie de la bankroll (SPEC §5.5). */
public record EtatBankroll(BigDecimal courante, BigDecimal misesEngagees, BigDecimal disponible,
        BigDecimal soldeFreebet) {
}
