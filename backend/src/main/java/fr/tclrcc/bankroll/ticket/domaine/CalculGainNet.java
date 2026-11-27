package fr.tclrcc.bankroll.ticket.domaine;

import java.math.BigDecimal;
import java.util.Optional;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/** Gain net d'un ticket (SPEC §5.1). */
public final class CalculGainNet {

    private CalculGainNet() {
    }

    /**
     * @return le gain net arrondi à 2 décimales HALF_UP, ou vide pour un ticket EN_COURS (non compté)
     */
    public static Optional<BigDecimal> calculer(ReglementTicket ticket) {
        if (!ticket.statut().estRegle()) {
            return Optional.empty();
        }
        BigDecimal mise = ticket.mise();
        if (ticket.gainCredite() != null && ticket.statut().accepteGainCredite()) {
            // Le montant réellement crédité par Betclic prime sur le calcul (GAGNE ou REMBOURSE seulement :
            // pour PERDU, CASH_OUT et ANNULE il est ignoré).
            BigDecimal credite = ticket.gainCredite();
            return Optional.of(Montants.euros(ticket.freebet() ? credite : credite.subtract(mise)));
        }
        BigDecimal gain = switch (ticket.statut()) {
            // mise × (cote − 1) = mise × cote − mise : même formule pour un freebet, seule la sortie de bankroll diffère.
            case GAGNE -> mise.multiply(ticket.coteFinale().subtract(BigDecimal.ONE));
            case PERDU -> ticket.freebet() ? BigDecimal.ZERO : mise.negate();
            case CASH_OUT -> ticket.freebet()
                    ? ticket.montantCashOut()
                    : ticket.montantCashOut().subtract(mise);
            case REMBOURSE, ANNULE -> BigDecimal.ZERO;
            case EN_COURS -> throw new IllegalStateException("inatteignable");
        };
        return Optional.of(Montants.euros(gain));
    }
}
