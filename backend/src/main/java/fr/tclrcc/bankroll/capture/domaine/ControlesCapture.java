package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/** Contrôles non bloquants d'une lecture (SPEC §13) : ils affichent un avertissement, rien de plus. */
public final class ControlesCapture {

    private static final BigDecimal ECART_MAX = new BigDecimal("0.02");
    private static final BigDecimal CENTIME = new BigDecimal("0.01");

    /** Résultat d'un contrôle de cohérence ; {@code IMPOSSIBLE} quand il manque une valeur. */
    enum Etat {
        OK, ECART, IMPOSSIBLE
    }

    private ControlesCapture() {
    }

    public static List<Avertissement> controler(TicketLu ticket) {
        List<Avertissement> avertissements = new ArrayList<>();
        if (ticket.plusieursTickets()) {
            avertissements.add(new Avertissement(Avertissement.Type.PLUSIEURS_TICKETS, null, null));
        }
        if (ticket.nbAnnonce() != null && ticket.nbAnnonce() != ticket.selections().size()) {
            avertissements.add(new Avertissement(Avertissement.Type.NB_SELECTIONS,
                    BigDecimal.valueOf(ticket.selections().size()), BigDecimal.valueOf(ticket.nbAnnonce())));
        }
        if (coteTotale(ticket) == Etat.ECART) {
            avertissements.add(new Avertissement(Avertissement.Type.ECART_COTE_TOTALE, ticket.coteTotale(),
                    Montants.euros(produit(ticket))));
        }
        if (gains(ticket) == Etat.ECART) {
            avertissements.add(new Avertissement(Avertissement.Type.ECART_GAINS, ticket.gainsPossibles(),
                    Montants.euros(ticket.mise().multiply(ticket.coteTotale()))));
        }
        return avertissements;
    }

    /** Produit des cotes lues contre cote totale lue : écart de plus de 2 % de la valeur lue. */
    static Etat coteTotale(TicketLu ticket) {
        if (ticket.type() == TypeTicketLu.SIMPLE && ticket.selections().size() == 1) {
            // La cote totale d'un simple est celle de sa sélection : le contrôle ne dirait rien.
            return Etat.IMPOSSIBLE;
        }
        BigDecimal produit = produit(ticket);
        if (produit == null || ticket.coteTotale() == null) {
            return Etat.IMPOSSIBLE;
        }
        return ecart(ticket.coteTotale(), produit).compareTo(seuil(ticket.coteTotale())) > 0 ? Etat.ECART : Etat.OK;
    }

    /**
     * Mise × cote totale contre gains possibles lus : plus de 2 % <em>et</em> plus d'un centime d'écart (l'arrondi au
     * centime dépasse 2 % sur les très petites mises).
     */
    static Etat gains(TicketLu ticket) {
        if (ticket.mise() == null || ticket.coteTotale() == null || ticket.gainsPossibles() == null) {
            return Etat.IMPOSSIBLE;
        }
        BigDecimal ecart = ecart(ticket.gainsPossibles(), ticket.mise().multiply(ticket.coteTotale()));
        return ecart.compareTo(seuil(ticket.gainsPossibles()).max(CENTIME)) > 0 ? Etat.ECART : Etat.OK;
    }

    private static BigDecimal produit(TicketLu ticket) {
        if (ticket.selections().isEmpty()
                || ticket.selections().stream().map(SelectionLue::cote).anyMatch(Objects::isNull)) {
            return null;
        }
        return ticket.selections().stream().map(SelectionLue::cote).reduce(BigDecimal.ONE, BigDecimal::multiply);
    }

    private static BigDecimal ecart(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs();
    }

    private static BigDecimal seuil(BigDecimal reference) {
        return reference.multiply(ECART_MAX);
    }
}
