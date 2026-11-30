package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Une sélection lue sur la capture. Un champ absent vaut null et figure dans {@code doutes} ({@link Doute#ABSENT}).
 *
 * @param match      « Équipe A - Équipe B »
 * @param choix      sans le suffixe « (ou son remplaçant) » : il est ajouté à l'enregistrement
 * @param remplacant variante « + son remplaçant »
 * @param famille    « Buteur » ou « Décisif » si le marché le dit clairement, sinon null
 */
public record SelectionLue(String match, String marche, String choix, BigDecimal cote, boolean remplacant,
        String famille, Map<Champ, Doute> doutes) {

    public SelectionLue {
        doutes = Map.copyOf(doutes);
    }

    Object valeur(Champ champ) {
        return switch (champ) {
            case MATCH -> match;
            case MARCHE -> marche;
            case CHOIX -> choix;
            case COTE -> cote;
            default -> null;
        };
    }

    SelectionLue avecDoutes(Map<Champ, Doute> nouveaux) {
        return new SelectionLue(match, marche, choix, cote, remplacant, famille, nouveaux);
    }
}
