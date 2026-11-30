package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.util.List;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/** Tickets freebet réglés, à part : exclus du ROI et de tous les tableaux (SPEC §5.6). */
public record BilanFreebets(int nbTickets, BigDecimal gainNet) {

    public static BilanFreebets de(List<TicketStat> freebets) {
        return new BilanFreebets(freebets.size(),
                Montants.somme(freebets.stream().map(TicketStat::gainNet).toList()));
    }
}
