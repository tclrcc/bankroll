package fr.tclrcc.bankroll.stats.domaine;

import java.time.LocalDate;
import java.util.List;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * Périmètre des statistiques (SPEC §5.6) : tickets réglés, journée de jeu dans la période (bornes incluses), freebets
 * exclus. Un ticket ANNULE chez Betclic n'a jamais été joué : il est écarté, comme du plafond soirée.
 */
public final class PerimetreStats {

    private PerimetreStats() {
    }

    public static boolean dansLaPeriode(LocalDate jour, LocalDate du, LocalDate au) {
        return (du == null || !jour.isBefore(du)) && (au == null || !jour.isAfter(au));
    }

    private static boolean joue(TicketStat t) {
        return t.statut() != StatutTicket.EN_COURS && t.statut() != StatutTicket.ANNULE;
    }

    /** Tickets réglés non freebet de la période. */
    public static List<TicketStat> reglesHorsFreebet(List<TicketStat> tickets, LocalDate du, LocalDate au) {
        return tickets.stream()
                .filter(t -> joue(t) && !t.freebet() && dansLaPeriode(t.journeeJeu(), du, au))
                .toList();
    }

    /** Tickets freebet réglés de la période (présentés à part). */
    public static List<TicketStat> freebetsRegles(List<TicketStat> tickets, LocalDate du, LocalDate au) {
        return tickets.stream()
                .filter(t -> joue(t) && t.freebet() && dansLaPeriode(t.journeeJeu(), du, au))
                .toList();
    }
}
