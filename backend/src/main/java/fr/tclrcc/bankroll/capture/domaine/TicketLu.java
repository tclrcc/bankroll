package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Le ticket lu sur une capture, avant rapprochement avec le journal. Un champ absent vaut null et figure dans
 * {@code doutes}.
 *
 * @param nbAnnonce        n de « Combiné (n) », 1 pour un simple, null si illisible
 * @param coteTotale       pour un simple : la cote de la sélection
 * @param plusieursTickets la capture contient un autre ticket plus bas (ignoré)
 */
public record TicketLu(TypeTicketLu type, Integer nbAnnonce, List<SelectionLue> selections, BigDecimal coteTotale,
        BigDecimal mise, BigDecimal gainsPossibles, Map<Champ, Doute> doutes, boolean plusieursTickets) {

    public TicketLu {
        selections = List.copyOf(selections);
        doutes = Map.copyOf(doutes);
    }

    Object valeur(Champ champ) {
        return switch (champ) {
            case COTE_TOTALE -> coteTotale;
            case MISE -> mise;
            case GAINS_POSSIBLES -> gainsPossibles;
            default -> null;
        };
    }

    TicketLu avec(List<SelectionLue> nouvelles, Map<Champ, Doute> nouveaux) {
        return new TicketLu(type, nbAnnonce, nouvelles, coteTotale, mise, gainsPossibles, nouveaux, plusieursTickets);
    }
}
