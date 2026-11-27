package fr.tclrcc.bankroll.ticket.domaine;

import java.math.BigDecimal;
import java.util.Objects;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/**
 * Données nécessaires au calcul du gain net d'un ticket (SPEC §5.1).
 *
 * @param montantCashOut requis si le statut est CASH_OUT
 * @param gainCredite    montant total réellement crédité par Betclic (mise incluse pour une mise réelle), nullable
 */
public record ReglementTicket(
        StatutTicket statut,
        BigDecimal mise,
        boolean freebet,
        BigDecimal coteFinale,
        BigDecimal montantCashOut,
        BigDecimal gainCredite) {

    public static final BigDecimal COTE_MINIMALE = new BigDecimal("1.01");

    public ReglementTicket {
        Objects.requireNonNull(statut, "statut");
        Objects.requireNonNull(mise, "mise");
        Objects.requireNonNull(coteFinale, "coteFinale");
        if (mise.signum() <= 0) {
            throw new IllegalArgumentException("La mise doit être > 0 : " + mise);
        }
        if (coteFinale.compareTo(COTE_MINIMALE) < 0) {
            throw new IllegalArgumentException("La cote finale doit être ≥ 1,01 : " + coteFinale);
        }
        if (statut == StatutTicket.CASH_OUT && montantCashOut == null) {
            throw new IllegalArgumentException("Montant de cash out requis pour un ticket CASH_OUT");
        }
        if (montantCashOut != null && montantCashOut.signum() < 0) {
            throw new IllegalArgumentException("Le montant de cash out ne peut pas être négatif : " + montantCashOut);
        }
        if (gainCredite != null && gainCredite.signum() < 0) {
            throw new IllegalArgumentException("Le gain crédité ne peut pas être négatif : " + gainCredite);
        }
        mise = Montants.euros(mise);
        montantCashOut = Montants.eurosOuNull(montantCashOut);
        gainCredite = Montants.eurosOuNull(gainCredite);
    }
}
