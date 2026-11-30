package fr.tclrcc.bankroll.ticket.domaine;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Variante « + remplaçant » d'une sélection Buteur ou Décisif (SPEC §4.4) : le choix devient
 * « Nikola Krstovic (ou son remplaçant) » et la sélection porte {@code remplacant = true}. Les deux opérations sont
 * idempotentes.
 */
public final class Remplacant {

    public static final String SUFFIXE = " (ou son remplaçant)";

    private Remplacant() {
    }

    /** Ajoute « (ou son remplaçant) » au choix, une seule fois. */
    public static String ajouter(String choix) {
        String propre = choix.strip();
        return estPresent(propre) ? propre : propre + SUFFIXE;
    }

    /** Retire « (ou son remplaçant) » du choix s'il y est. */
    public static String retirer(String choix) {
        String propre = choix.strip();
        return estPresent(propre) ? propre.substring(0, propre.length() - SUFFIXE.length() + 1).strip() : propre;
    }

    public static boolean estPresent(String choix) {
        return choix.strip().toLowerCase(Locale.ROOT).endsWith(SUFFIXE.strip().toLowerCase(Locale.ROOT));
    }

    /** Vrai pour les familles qui proposent la bascule « + remplaçant » : Buteur et Décisif (sans casse ni accent). */
    public static boolean familleConcernee(String famille) {
        if (famille == null) {
            return false;
        }
        String normalisee = Normalizer.normalize(famille.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return normalisee.equals("buteur") || normalisee.equals("decisif");
    }
}
