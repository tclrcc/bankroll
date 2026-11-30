package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Remise en forme des textes et des nombres lus par l'OCR (SPEC §13). */
final class NormalisationTexte {

    private static final Pattern ICONE_EN_TETE = Pattern.compile("^[©®@•●°*»\\s]+");
    private static final Pattern TEMPS_REG = Pattern.compile("[(\\[]\\s*[^\\s()]{0,2}\\s*\\.?\\s*r[ée]g\\.?\\s*[)\\]]",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PLUS_OU_MOINS_DE = Pattern.compile("^([+\\-–])\\s*de\\s*(?=\\d)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern QUE_DES_SCORES = Pattern.compile("[\\dOoUu\\s,.;\\-–]+");
    private static final Pattern SCORE = Pattern.compile("([\\dO])\\s*[-–]\\s*([\\dO])");
    private static final Pattern SUFFIXE_REMPLACANT = Pattern.compile(
            "\\s*\\(?\\s*(?:\\+|ou|et)\\s*son\\s+rempla[cç]ant\\s*\\)?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SON_REMPLACANT = Pattern.compile("\\bson\\s+remplacant\\b");
    private static final Pattern DECIMAL = Pattern.compile("(\\d{1,6})[.,](\\d{2})");
    private static final Pattern SANS_VIRGULE = Pattern.compile("(\\d{1,4})(\\d{2})");
    private static final int LETTRES_MIN = 5;

    /**
     * Mots courants des marchés Betclic : seuls eux servent à corriger une lettre mal lue, et seulement dans le marché.
     * Les noms d'équipes et de joueurs ne sont jamais corrigés.
     */
    private static final List<String> VOCABULAIRE = List.of("résultat", "résultats", "match", "matchs", "score",
            "scores", "exact", "exacte", "exacts", "multichoix", "joueur", "joueurs", "joueuse", "remplaçant",
            "décisif", "décisive", "buteur", "buteurs", "buteuse", "passeur", "passeurs", "passeuse", "nombre",
            "total", "totale", "équipe", "équipes", "marque", "marquent", "double", "chance", "mi-temps", "seule",
            "remboursé", "handicap", "vainqueur", "vainqueurs");

    /** Nombre lu ; {@code repare} : il a fallu le corriger (virgule perdue, O pour 0…). */
    record Nombre(BigDecimal valeur, boolean repare) {
    }

    private NormalisationTexte() {
    }

    /**
     * Betclic affiche toujours deux décimales : « 59, 35 » → 59,35 et « 225 » → 2,25 (réparé). Les lettres qui
     * ressemblent à un chiffre ne sont corrigées que si le texte est surtout fait de chiffres.
     */
    static Optional<Nombre> nombre(String texte) {
        String brut = texte.replaceAll("[\\s\\u00a0\\u202f€]", "").replaceAll("^[^\\p{Alnum}]+|[^\\p{Alnum}]+$", "");
        if (brut.isEmpty() || brut.length() > 9) {
            return Optional.empty();
        }
        String chiffres = brut.replace('O', '0').replace('o', '0').replace('l', '1').replace('I', '1')
                .replace('|', '1').replace('S', '5');
        long dejaChiffres = brut.chars().filter(Character::isDigit).count();
        if (dejaChiffres * 2 < chiffres.chars().filter(Character::isDigit).count()) {
            return Optional.empty();
        }
        boolean repare = !chiffres.equals(brut);
        Matcher decimal = DECIMAL.matcher(chiffres);
        if (decimal.matches()) {
            return Optional.of(new Nombre(new BigDecimal(decimal.group(1) + "." + decimal.group(2)), repare));
        }
        Matcher sansVirgule = SANS_VIRGULE.matcher(chiffres);
        if (sansVirgule.matches()) {
            return Optional.of(new Nombre(new BigDecimal(sansVirgule.group(1) + "." + sansVirgule.group(2)), true));
        }
        return Optional.empty();
    }

    static String marche(String brut) {
        String texte = TEMPS_REG.matcher(base(brut)).replaceAll("(t. rég)");
        String[] mots = texte.split(" ");
        for (int i = 0; i < mots.length; i++) {
            mots[i] = corrigerMot(mots[i], i == 0);
        }
        return String.join(" ", mots);
    }

    static String choix(String brut) {
        String texte = base(brut);
        if (QUE_DES_SCORES.matcher(texte).matches()) {
            List<String> scores = new ArrayList<>();
            Matcher m = SCORE.matcher(texte);
            while (m.find()) {
                scores.add((m.group(1) + " - " + m.group(2)).replace('O', '0'));
            }
            if (!scores.isEmpty()) {
                return enumerer(scores);
            }
        }
        return PLUS_OU_MOINS_DE.matcher(texte).replaceFirst("$1 de ").replace('–', '-');
    }

    /** Nom d'équipe sans les signes parasites des bords (l'orthographe n'est jamais corrigée). */
    static String equipe(String brut) {
        return base(brut).replaceAll("^[^\\p{L}\\p{N}]+", "").replaceAll("[^\\p{L}\\p{N})'’.]+$", "").strip();
    }

    /** Le marché ou le choix annonce la variante « + son remplaçant ». */
    static boolean remplacant(String marche, String choix) {
        return SON_REMPLACANT.matcher(Textes.sansAccents(texteOuVide(marche) + " " + texteOuVide(choix))).find();
    }

    /** « Pavlidis (ou son remplaçant) » → « Pavlidis » : le suffixe est ajouté à l'enregistrement (SPEC §4.4). */
    static String sansRemplacant(String choix) {
        return SUFFIXE_REMPLACANT.matcher(choix).replaceFirst("").strip();
    }

    /** « Décisif » ou « Buteur » quand le marché le dit, sauf s'il combine plusieurs marchés ; sinon null. */
    static String famille(String marche) {
        String texte = Textes.sansAccents(texteOuVide(marche));
        if (texte.contains("&")) {
            return null;
        }
        return texte.contains("decisif") ? "Décisif" : texte.contains("buteur") ? "Buteur" : null;
    }

    private static String base(String brut) {
        return ICONE_EN_TETE.matcher(brut.replaceAll("[\\s\\u00a0\\u202f]+", " ")).replaceFirst("").strip();
    }

    private static String enumerer(List<String> scores) {
        if (scores.size() == 1) {
            return scores.getFirst();
        }
        return String.join(", ", scores.subList(0, scores.size() - 1)) + " ou " + scores.getLast();
    }

    private static String corrigerMot(String mot, boolean premier) {
        if (mot.length() < LETTRES_MIN || mot.startsWith("(")) {
            return mot;
        }
        String minuscule = mot.toLowerCase(Locale.ROOT);
        if (VOCABULAIRE.contains(minuscule)) {
            return mot;
        }
        List<String> proches = VOCABULAIRE.stream()
                .filter(v -> v.length() >= LETTRES_MIN && Textes.distance(minuscule, v) == 1)
                .toList();
        if (proches.size() != 1) {
            return mot;
        }
        String corrige = proches.getFirst();
        return premier || Character.isUpperCase(mot.charAt(0))
                ? Character.toUpperCase(corrige.charAt(0)) + corrige.substring(1)
                : corrige;
    }

    private static String texteOuVide(String texte) {
        return texte == null ? "" : texte;
    }
}
