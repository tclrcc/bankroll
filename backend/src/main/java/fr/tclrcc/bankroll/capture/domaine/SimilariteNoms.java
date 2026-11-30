package fr.tclrcc.bankroll.capture.domaine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ressemblance de deux noms de match (SPEC §13), de 0 à 100 : « Casa Pia - Braga » (journal) et « Casa Pia Atletico -
 * Sporting Braga » (Betclic). Les équipes sont comparées dans l'ordre domicile / extérieur.
 */
final class SimilariteNoms {

    /** Au-dessus de 50 : « Real » / « Atlético » Madrid ont un mot sur deux en commun. */
    static final int EQUIPE_MIN = 60;
    static final int MATCH_MIN = 75;

    /** Deux mots se correspondent à partir de 80 % de lettres communes (distance de Levenshtein). */
    private static final int MOT_MIN = 80;
    private static final int POIDS_COUVERTURE = 70;
    private static final int POIDS_DICE = 30;

    /** Sigles sans valeur pour distinguer deux clubs (« Real », « Atlético », « Sporting » n'en font pas partie). */
    private static final Set<String> SIGLES = Set.of("fc", "cf", "ac", "as", "sc", "afc", "ssc", "rc", "cd", "ud", "us",
            "sv", "bk", "fk", "sk", "if", "cp", "vfb", "vfl", "tsg", "ogc", "losc", "rcd", "acf", "ca");
    private static final Map<String, String> ALIAS = Map.of("man", "manchester", "utd", "united");
    private static final Pattern PSG = Pattern.compile("\\bparis (?:sg|s g|st germain|saint germain)\\b");
    private static final Pattern SEPARATEUR = Pattern.compile("\\s+[-–—]\\s+");
    /** Équipes féminines, de jeunes ou réserves : jamais confondues avec l'équipe première. */
    private static final Pattern CATEGORIE = Pattern.compile(
            "\\((f|w)\\)|\\b(femin|women)\\p{L}*|\\b(u ?\\d{2})\\b|\\b(ii)\\b");

    private SimilariteNoms() {
    }

    /** Les deux équipes d'un match, ou null si le nom n'en contient pas exactement deux. */
    static List<String> equipes(String match) {
        if (match == null) {
            return null;
        }
        String[] equipes = SEPARATEUR.split(match.strip());
        return equipes.length == 2 ? List.of(equipes) : null;
    }

    /** Mots qui identifient une équipe : sans accents, sigles ni initiales. */
    static List<String> motsEquipe(String equipe) {
        String texte = PSG.matcher(Textes.sansAccents(equipe).replaceAll("[^\\p{L}\\p{N}]+", " ").strip())
                .replaceAll("psg");
        List<String> tous = Arrays.stream(texte.split(" ")).filter(m -> !m.isEmpty())
                .map(m -> ALIAS.getOrDefault(m, m)).toList();
        List<String> utiles = tous.stream().filter(m -> m.length() > 1 && !SIGLES.contains(m)).toList();
        return utiles.isEmpty() ? tous : utiles;
    }

    /** 0 si l'un des noms n'a pas deux équipes, si une équipe est trop différente ou si la catégorie diffère. */
    static int matchs(String a, String b) {
        List<String> equipesA = equipes(a);
        List<String> equipesB = equipes(b);
        if (equipesA == null || equipesB == null || !categories(a).equals(categories(b))) {
            return 0;
        }
        int domicile = mots(motsEquipe(equipesA.get(0)), motsEquipe(equipesB.get(0)));
        int exterieur = mots(motsEquipe(equipesA.get(1)), motsEquipe(equipesB.get(1)));
        return Math.min(domicile, exterieur) < EQUIPE_MIN ? 0 : (domicile + exterieur) / 2;
    }

    /** 70 % de couverture de la liste la plus courte + 30 % de coefficient de Dice. */
    static int mots(List<String> a, List<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        List<String> courte = a.size() <= b.size() ? a : b;
        List<String> restants = new ArrayList<>(a.size() <= b.size() ? b : a);
        int communs = 0;
        for (String mot : courte) {
            for (int i = 0; i < restants.size(); i++) {
                if (memeMot(mot, restants.get(i))) {
                    restants.remove(i);
                    communs++;
                    break;
                }
            }
        }
        return POIDS_COUVERTURE * communs / courte.size() + POIDS_DICE * 2 * communs / (a.size() + b.size());
    }

    static boolean memeMot(String a, String b) {
        int longueur = Math.max(a.length(), b.length());
        return a.equals(b) || 100 * (longueur - Textes.distance(a, b)) >= MOT_MIN * longueur;
    }

    private static Set<String> categories(String match) {
        Set<String> categories = new TreeSet<>();
        Matcher m = CATEGORIE.matcher(Textes.sansAccents(match));
        while (m.find()) {
            categories.add(m.group(1) != null || m.group(2) != null ? "feminine" : m.group().replace(" ", ""));
        }
        return categories;
    }
}
