package fr.tclrcc.bankroll.capture.domaine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ce qui définit un pari dans un match donné (SPEC §13). Les {@code criteres} doivent être identiques, quelle que soit
 * la ressemblance des textes : période, plus / moins, oui / non, nombres, scores exacts, équipe visée, type de marché.
 * Le reste (mots du marché et du choix) est comparé par similarité.
 */
record SignaturePari(Set<String> criteres, List<String> marche, List<List<String>> choix, boolean joueurs,
        boolean remplacant) {

    static final int MARCHE_MIN = 60;
    static final int CHOIX_MIN = 70;
    static final int SCORE_MIN = 75;

    private static final int POIDS_MARCHE = 45;
    private static final int POIDS_CHOIX = 55;
    /** Un nom de joueur partiel (« Pavlidis » pour « Vangelis Pavlidis ») est un peu moins sûr. */
    private static final int JOUEUR_PARTIEL = 90;

    private static final Pattern SON_REMPLACANT = Pattern.compile("\\(?\\s*(?:\\+|ou|et)\\s*son remplacant\\s*\\)?");
    /** Précisions sans effet sur le pari. Les autres parenthèses du marché comptent (« remboursé si match nul »). */
    private static final Pattern SANS_EFFET = Pattern.compile(
            "\\((?:dans le )?(?:t\\.? ?reg\\.?|temps reglementaire)\\)|\\(seules?\\)|\\(buteur ou passeur[^)]*\\)");
    private static final Pattern PARENTHESES = Pattern.compile("\\([^)]*\\)");
    private static final Pattern SCORE = Pattern.compile("(?<!\\d)(?<!\\d[,.])(\\d) ?[-–] ?(\\d)(?!\\d|[,.]\\d)");
    private static final Pattern NOMBRE = Pattern.compile("\\d+(?:[.,]\\d+)?");
    private static final Pattern MOTS = Pattern.compile("[\\p{L}\\p{N}#]+");

    /** Motif → critère, dans l'ordre : chaque motif trouvé est retiré du texte (sauf les types de marché). */
    private static final Map<Pattern, String> A_RETIRER = new LinkedHashMap<>();
    private static final Map<Pattern, String> TYPES = new LinkedHashMap<>();

    static {
        A_RETIRER.put(Pattern.compile("mi-?temps ?/ ?fin de match|mt ?/ ?fm"), "type:mi-temps/fin");
        A_RETIRER.put(Pattern.compile("(?:dans )?chaque (?:mi-?temps|mt)\\b"), "type:chaque mi-temps");
        A_RETIRER.put(Pattern.compile("\\b(?:mi-?temps|mt) avec le plus de buts"), "type:mi-temps la plus prolifique");
        A_RETIRER.put(Pattern.compile("\\b(?:1(?:ere|re|er)?|premiere) (?:mi-?temps|mt)\\b"), "periode:1");
        A_RETIRER.put(Pattern.compile("\\b(?:2(?:eme|nde|nd|e)?|seconde|deuxieme) (?:mi-?temps|mt)\\b"), "periode:2");
        A_RETIRER.put(Pattern.compile("\\b(?:les )?(?:2|deux) (?:equipes )?marquent\\b|\\bbtts\\b"),
                "type:les deux marquent");
        A_RETIRER.put(Pattern.compile("\\bou (?:plus\\b(?! de| d['’])|\\+(?! ?de))"), "sens:au moins");
        A_RETIRER.put(Pattern.compile("\\bau moins\\b"), "sens:au moins");
        A_RETIRER.put(Pattern.compile("\\bplus d(?:e\\b|['’])|\\+ ?de\\b"), "sens:plus");
        A_RETIRER.put(Pattern.compile("\\bmoins d(?:e\\b|['’])|(?<![\\p{L}\\d] )- ?de\\b"), "sens:moins");
        A_RETIRER.put(Pattern.compile("\\boui\\b"), "reponse:oui");
        A_RETIRER.put(Pattern.compile("\\bnon\\b|\\bne \\p{L}+ pas\\b"), "reponse:non");

        for (String type : List.of("rembours", "double chance", "handicap", "buteu", "decisi", "passeu", "exact",
                "corner", "carton", "tirs?\\b", "penalty", "premier", "dernier", "qualifi", "chaque", "impair",
                "encaisse", "\\bsets?\\b", "\\bjeux?\\b", "\\baces?\\b", "break", "tie", "ecart", "mycombi",
                "prolongation", "minute", "titulaire", "faute", "arret", "&", "\\bou\\b", "\\bet\\b", " \\+ ")) {
            TYPES.put(Pattern.compile(type), "type:" + type);
        }
    }

    private static final Set<String> MOTS_VIDES_MARCHE = Set.of("de", "du", "des", "le", "la", "les", "d", "l", "a",
            "au", "en", "dans", "un", "une", "nombre", "match", "ou", "et");
    private static final Set<String> MOTS_VIDES_CHOIX = Set.of("de", "du", "des", "le", "la", "les", "d", "l", "a",
            "au", "en", "dans", "un", "une", "but", "buts", "score", "gagne", "victoire", "ou", "et");

    /**
     * @param domicile  mots qui désignent l'équipe à domicile (noms Betclic et journal réunis)
     * @param exterieur idem pour l'équipe à l'extérieur
     */
    static SignaturePari de(String marche, String choix, boolean remplacant, Set<String> domicile,
            Set<String> exterieur) {
        String texteMarche = Textes.sansAccents(marche == null ? "" : marche);
        String texteChoix = Textes.sansAccents(choix == null ? "" : choix);
        boolean avecRemplacant = remplacant || SON_REMPLACANT.matcher(texteMarche).find()
                || SON_REMPLACANT.matcher(texteChoix).find();
        texteMarche = SANS_EFFET.matcher(SON_REMPLACANT.matcher(texteMarche).replaceAll(" ")).replaceAll(" ");
        texteChoix = PARENTHESES.matcher(SON_REMPLACANT.matcher(texteChoix).replaceAll(" ")).replaceAll(" ");

        Set<String> criteres = new TreeSet<>();
        boolean joueurs = texteMarche.contains("buteu") || texteMarche.contains("decisi");
        texteChoix = extraire(SCORE, texteChoix, criteres);
        if (criteres.isEmpty()) {
            ajouterTypes(texteChoix, criteres);
        }
        for (Map.Entry<Pattern, String> e : A_RETIRER.entrySet()) {
            texteMarche = retirer(e.getKey(), e.getValue(), texteMarche, criteres);
            texteChoix = retirer(e.getKey(), e.getValue(), texteChoix, criteres);
        }
        ajouterTypes(texteMarche, criteres);
        texteMarche = extraire(NOMBRE, texteMarche, criteres);
        texteChoix = extraire(NOMBRE, texteChoix, criteres);

        List<String> motsMarche = equipes(mots(texteMarche), domicile, exterieur, criteres);
        List<List<String>> motsChoix = new ArrayList<>();
        // L'ordre compte : « Nul / Espanyol » (mi-temps / fin de match) n'est pas « Espanyol / Nul ».
        for (String partie : texteChoix.split("\\s+/\\s+")) {
            List<String> mots = mots(partie);
            mots = joueurs ? mots : equipes(mots, domicile, exterieur, criteres);
            if (!joueurs) {
                mots = mots.stream().filter(m -> !MOTS_VIDES_CHOIX.contains(m)).toList();
            }
            if (!mots.isEmpty()) {
                motsChoix.add(mots);
            }
        }
        return new SignaturePari(criteres, motsMarche.stream().filter(m -> !MOTS_VIDES_MARCHE.contains(m)).toList(),
                motsChoix, joueurs, avecRemplacant);
    }

    /** Score de 0 à 100 ; 0 si les deux paris sont différents ou trop peu ressemblants. */
    int comparer(SignaturePari autre) {
        if (!criteres.equals(autre.criteres) || joueurs != autre.joueurs) {
            return 0;
        }
        int scoreMarche = SimilariteNoms.mots(marche, autre.marche);
        if (marche.isEmpty() && autre.marche.isEmpty()) {
            // Tout le marché est dans les critères (« Les 2 équipes marquent »), déjà identiques.
            scoreMarche = criteres.isEmpty() ? 0 : 100;
        }
        int scoreChoix = comparerChoix(autre);
        int score = (POIDS_MARCHE * scoreMarche + POIDS_CHOIX * scoreChoix) / 100;
        return scoreMarche < MARCHE_MIN || scoreChoix < CHOIX_MIN || score < SCORE_MIN ? 0 : score;
    }

    private int comparerChoix(SignaturePari autre) {
        if (choix.isEmpty() && autre.choix.isEmpty()) {
            return criteres.isEmpty() ? 0 : 100;
        }
        if (choix.size() != autre.choix.size()) {
            return 0;
        }
        int pire = 100;
        for (int i = 0; i < choix.size(); i++) {
            pire = Math.min(pire, joueurs ? joueur(choix.get(i), autre.choix.get(i))
                    : SimilariteNoms.mots(choix.get(i), autre.choix.get(i)));
        }
        return pire;
    }

    /** Même nom de famille, et prénoms compatibles : « Andreas », « A. » ou absent. */
    private static int joueur(List<String> a, List<String> b) {
        if (!SimilariteNoms.memeMot(a.getLast(), b.getLast())) {
            return 0;
        }
        List<String> courts = a.size() <= b.size() ? a : b;
        List<String> longs = a.size() <= b.size() ? b : a;
        boolean exact = a.size() == b.size();
        for (String prenom : courts.subList(0, courts.size() - 1)) {
            boolean initiale = longs.subList(0, longs.size() - 1).stream()
                    .anyMatch(p -> (prenom.length() == 1 || p.length() == 1) && p.charAt(0) == prenom.charAt(0));
            boolean complet = longs.subList(0, longs.size() - 1).stream()
                    .anyMatch(p -> SimilariteNoms.memeMot(prenom, p));
            if (!initiale && !complet) {
                return 0;
            }
            exact &= complet;
        }
        return exact ? 100 : JOUEUR_PARTIEL;
    }

    private static void ajouterTypes(String texte, Set<String> criteres) {
        TYPES.forEach((motif, type) -> {
            if (motif.matcher(texte).find()) {
                criteres.add(type);
            }
        });
    }

    private static String retirer(Pattern motif, String critere, String texte, Set<String> criteres) {
        Matcher m = motif.matcher(texte);
        if (!m.find()) {
            return texte;
        }
        criteres.add(critere);
        return m.replaceAll(" ");
    }

    /** Ajoute chaque score (« score:0-1 ») ou nombre (« nombre:0.5 ») aux critères et le retire du texte. */
    private static String extraire(Pattern motif, String texte, Set<String> criteres) {
        Matcher m = motif.matcher(texte);
        boolean score = motif == SCORE;
        while (m.find()) {
            criteres.add(score ? "score:" + m.group(1) + "-" + m.group(2)
                    : "nombre:" + m.group().replace(',', '.'));
        }
        return m.reset().replaceAll(" ");
    }

    private static List<String> mots(String texte) {
        return MOTS.matcher(texte).results().map(r -> r.group()).toList();
    }

    /** Remplace le nom d'une équipe du match par « #1 » ou « #2 », qui devient aussi un critère. */
    private static List<String> equipes(List<String> mots, Set<String> domicile, Set<String> exterieur,
            Set<String> criteres) {
        List<String> resultat = new ArrayList<>();
        for (String mot : mots) {
            boolean un = contient(domicile, mot);
            boolean deux = contient(exterieur, mot);
            if (un && deux) {
                // Mot commun aux deux équipes (« Madrid ») : il ne désigne personne.
                continue;
            }
            String equipe = un ? "#1" : deux ? "#2" : null;
            if (equipe == null) {
                resultat.add(mot);
            } else {
                criteres.add("equipe:" + equipe);
                if (resultat.isEmpty() || !resultat.getLast().equals(equipe)) {
                    resultat.add(equipe);
                }
            }
        }
        return resultat;
    }

    private static boolean contient(Set<String> equipe, String mot) {
        return mot.length() >= 3 && equipe.stream()
                .anyMatch(m -> SimilariteNoms.memeMot(m, mot));
    }
}
