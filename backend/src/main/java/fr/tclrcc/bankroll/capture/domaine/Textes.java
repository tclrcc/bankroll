package fr.tclrcc.bankroll.capture.domaine;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Comparaison tolérante de textes : normalisation et distance de Levenshtein. */
final class Textes {

    private static final Pattern DIACRITIQUES = Pattern.compile("\\p{M}+");

    private Textes() {
    }

    /** Minuscules sans accents, lettres barrées ou sans point comprises (ø, ł, đ, ı, ß, æ, œ). */
    static String sansAccents(String texte) {
        String minuscules = texte.replace('İ', 'I').toLowerCase(Locale.ROOT)
                .replace('ø', 'o').replace('ł', 'l').replace('đ', 'd').replace('ı', 'i')
                .replace("ß", "ss").replace("æ", "ae").replace("œ", "oe");
        return DIACRITIQUES.matcher(Normalizer.normalize(minuscules, Normalizer.Form.NFD)).replaceAll("");
    }

    static int distance(String a, String b) {
        int[] precedente = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            precedente[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int[] courante = new int[b.length() + 1];
            courante[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitution = precedente[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                courante[j] = Math.min(substitution, 1 + Math.min(precedente[j], courante[j - 1]));
            }
            precedente = courante;
        }
        return precedente[b.length()];
    }
}
