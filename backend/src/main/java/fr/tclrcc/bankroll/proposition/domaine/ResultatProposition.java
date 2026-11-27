package fr.tclrcc.bankroll.proposition.domaine;

import java.util.Locale;

/** Résultat d'une proposition dans le journal, colonne N « Résultat (G/P/R) » (SPEC §4.5). */
public enum ResultatProposition {
    EN_ATTENTE,
    GAGNE,
    PERDU,
    REMBOURSE;

    /** G, P ou R (casse et espaces ignorés) ; vide ou code inconnu → EN_ATTENTE. */
    public static ResultatProposition depuisCode(String code) {
        if (code == null) {
            return EN_ATTENTE;
        }
        return switch (code.strip().toUpperCase(Locale.ROOT)) {
            case "G" -> GAGNE;
            case "P" -> PERDU;
            case "R" -> REMBOURSE;
            default -> EN_ATTENTE;
        };
    }
}
