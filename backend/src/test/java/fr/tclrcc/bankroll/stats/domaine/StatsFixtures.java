package fr.tclrcc.bankroll.stats.domaine;

import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.ANNULE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.EN_ATTENTE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.GAGNE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.PERDU;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.Ressenti;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/** Fabriques de tickets et sélections pour les tests du domaine des statistiques. */
final class StatsFixtures {

    static final LocalDate J = LocalDate.of(2026, 11, 10);

    private StatsFixtures() {
    }

    static BigDecimal eur(String valeur) {
        return new BigDecimal(valeur);
    }

    static SelectionStat sel(String sport, String famille, String marche, ResultatSelection resultat) {
        return new SelectionStat(sport, famille, marche, resultat, false, null, null, null, false);
    }

    /** Sélection liée à une proposition du journal. */
    static SelectionStat liee(String famille, ResultatSelection resultat, String statut, String niveau, String version) {
        return new SelectionStat("Football", famille, "Marché", resultat, true, statut, niveau, version, false);
    }

    /** Sélection Buteur ou Décisif liée au journal, avec ou sans « ou son remplaçant ». */
    static SelectionStat joueur(String famille, boolean remplacant, ResultatSelection resultat) {
        return new SelectionStat("Football", famille, "Buteur", resultat, true, "Joueur", "⚠️", "Skill v3", remplacant);
    }

    static SelectionStat sel(ResultatSelection resultat) {
        return sel("Football", "Résultat", "1N2", resultat);
    }

    static TicketStat ticket(LocalDate jour, StatutTicket statut, String mise, String gain, SelectionStat... selections) {
        return new TicketStat(jour, statut, eur(mise), false, gain == null ? null : eur(gain), "Confiance", 1,
                Origine.PERSO, null, List.of(selections));
    }

    static TicketStat simple(StatutTicket statut, String mise, String gain, ResultatSelection resultat) {
        return ticket(J, statut, mise, gain, sel(resultat));
    }

    static TicketStat freebet(StatutTicket statut, String mise, String gain, ResultatSelection resultat) {
        return new TicketStat(J, statut, eur(mise), true, eur(gain), "Confiance", 1, Origine.PERSO, null,
                List.of(sel(resultat)));
    }

    static TicketStat avec(TicketStat t, String categorie, int ordre, Origine origine, Ressenti ressenti) {
        return new TicketStat(t.journeeJeu(), t.statut(), t.mise(), t.freebet(), t.gainNet(), categorie, ordre,
                origine, ressenti, t.selections());
    }

    static final ResultatSelection G = GAGNE;
    static final ResultatSelection P = PERDU;
    static final ResultatSelection A = ANNULE;
    static final ResultatSelection W = EN_ATTENTE;
}
