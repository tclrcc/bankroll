package fr.tclrcc.bankroll.importjournal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Lignes du journal telles que l'API Sheets les renvoie (UNFORMATTED_VALUE + FORMATTED_STRING), colonnes A → AE. */
public final class FixturesJournal {

    /** Ligne réelle : tennis, match perdu, colonnes Statut et Niveau du pari vides. */
    public static final List<Object> GOJO = Arrays.asList(
            "11/11/2026", "Tennis", "ATP Stockholm", "Gojo - Humbert", "Gagne au moins 1 set", "Gojo", "1,54",
            "", "60,0%", "1,67", "-7,6%", "1,54", "0,0%", "P", "-", "", "8e de finale...", "15:57", "Dur indoor",
            "ATP 250", "11,2%", "59,9%", "", "-4,9%", "N", "", "", "", "Skill v1", "Vainqueur et sets", "8,4%");

    private FixturesJournal() {
    }

    /** Ligne A→AE avec les colonnes utiles : date, sport, match, marché, choix, cote, résultat, statut, niveau, version, famille. */
    public static List<Object> ligne(String date, String sport, String match, String marche, String choix,
            Object cote, String resultat, String statut, String niveau, String version, String famille) {
        List<Object> l = new ArrayList<>(Collections.nCopies(31, ""));
        l.set(0, date);
        l.set(1, sport);
        l.set(2, "Compétition");
        l.set(3, match);
        l.set(4, marche);
        l.set(5, choix);
        l.set(6, cote);
        l.set(13, resultat);
        l.set(26, statut);
        l.set(27, niveau);
        l.set(28, version);
        l.set(29, famille);
        return l;
    }

    /** Proposition « Principal » de foot, Skill v3. */
    public static List<Object> principal(String date, String match, String choix, Object cote, String resultat) {
        return ligne(date, "Foot", match, "Résultat", choix, cote, resultat, "Principal", "✅", "Skill v3", "Résultat");
    }
}
