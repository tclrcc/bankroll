package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * Ticket vu par les calculs de bankroll et le cadre de mise.
 *
 * @param gainNet requis pour un ticket réglé, absent pour un ticket EN_COURS
 */
public record TicketBankroll(LocalDate journeeJeu, StatutTicket statut, BigDecimal mise, boolean freebet,
        BigDecimal gainNet) {

    public TicketBankroll {
        Objects.requireNonNull(journeeJeu, "journeeJeu");
        Objects.requireNonNull(statut, "statut");
        Objects.requireNonNull(mise, "mise");
        mise = Montants.euros(mise);
        gainNet = Montants.eurosOuNull(gainNet);
        if (statut.estRegle() && gainNet == null) {
            throw new IllegalArgumentException("Ticket " + statut + " sans gain net");
        }
        if (!statut.estRegle() && gainNet != null) {
            throw new IllegalArgumentException("Ticket EN_COURS avec un gain net");
        }
    }

    public boolean estRegle() {
        return statut.estRegle();
    }
}
