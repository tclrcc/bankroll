package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.Ressenti;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * Ticket vu par les statistiques.
 *
 * @param gainNet          absent pour un ticket EN_COURS
 * @param ordreCategorie   ordre d'affichage de la catégorie (SPEC §4.6)
 */
public record TicketStat(LocalDate journeeJeu, StatutTicket statut, BigDecimal mise, boolean freebet,
        BigDecimal gainNet, String categorie, int ordreCategorie, Origine origine, Ressenti ressenti,
        List<SelectionStat> selections) {

    public TicketStat {
        Objects.requireNonNull(journeeJeu, "journeeJeu");
        Objects.requireNonNull(statut, "statut");
        Objects.requireNonNull(mise, "mise");
        Objects.requireNonNull(categorie, "categorie");
        Objects.requireNonNull(origine, "origine");
        selections = List.copyOf(selections);
    }

    public int nbSelections() {
        return selections.size();
    }

    public boolean estCombine() {
        return selections.size() >= 2;
    }
}
