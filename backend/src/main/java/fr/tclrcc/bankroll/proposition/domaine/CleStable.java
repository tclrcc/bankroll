package fr.tclrcc.bankroll.proposition.domaine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Clé stable d'une proposition (SPEC §4.5) :
 * {@code sha256(normalise(date|sport|match|marche|choix|versionSkill))} + suffixe d'occurrence si doublon exact.
 * Le numéro de ligne n'entre pas dans la clé : trier ou insérer des lignes dans le Sheets ne la change pas.
 */
public final class CleStable {

    private static final DateTimeFormatter JJ_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    /** Tout blanc Unicode, espace insécable compris. */
    private static final Pattern BLANCS = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final String SEPARATEUR = "|";

    private CleStable() {
    }

    /** Trim, minuscules, blancs multiples réduits à un espace, accents conservés. null → "". */
    public static String normaliser(String valeur) {
        if (valeur == null) {
            return "";
        }
        return BLANCS.matcher(valeur).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }

    /** Clé de base (64 caractères hexadécimaux), sans suffixe d'occurrence. */
    public static String base(IdentitePari pari) {
        String date = pari.date() == null ? "" : JJ_MM_AAAA.format(pari.date());
        String source = String.join(SEPARATEUR,
                normaliser(date),
                normaliser(pari.sport()),
                normaliser(pari.match()),
                normaliser(pari.marche()),
                normaliser(pari.choix()),
                normaliser(pari.versionSkill()));
        return sha256(source);
    }

    /**
     * Clés de toutes les lignes d'un import, dans l'ordre reçu. La première occurrence d'un doublon exact garde la clé
     * de base, les suivantes prennent {@code -2}, {@code -3}… Deux doublons exacts portant les mêmes données, l'ordre
     * de tri du Sheets ne change pas ce que désigne chaque clé.
     */
    public static List<String> attribuer(List<IdentitePari> paris) {
        Map<String, Integer> occurrences = new HashMap<>();
        List<String> cles = new ArrayList<>(paris.size());
        for (IdentitePari pari : paris) {
            String base = base(pari);
            int n = occurrences.merge(base, 1, Integer::sum);
            cles.add(n == 1 ? base : base + "-" + n);
        }
        return List.copyOf(cles);
    }

    private static String sha256(String source) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
