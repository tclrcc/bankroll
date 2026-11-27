package fr.tclrcc.bankroll.proposition.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Lecture tolérante des cellules du journal (SPEC §7) : nombres en {@code 1.5} ou {@code "1,50"}, pourcentages,
 * dates jj/mm/aaaa, cellules vides.
 */
public final class ValeursCellule {

    private static final DateTimeFormatter JJ_MM_AAAA = DateTimeFormatter.ofPattern("d/M/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    /** Origine des numéros de série de date de Google Sheets. */
    private static final LocalDate EPOQUE_SHEETS = LocalDate.of(1899, 12, 30);
    private static final Pattern BLANCS_ET_EURO = Pattern.compile("[\\s€]+", Pattern.UNICODE_CHARACTER_CLASS);

    private ValeursCellule() {
    }

    /** Texte sans blancs autour ; null si la cellule est vide. */
    public static String texte(Object cellule) {
        if (cellule == null) {
            return null;
        }
        String texte = cellule.toString().strip();
        return texte.isEmpty() ? null : texte;
    }

    /** Nombre : {@code 1.5}, {@code "1,50"}, {@code "1.5"}, {@code "1 234,50"}. Vide si absent ou illisible. */
    public static Optional<BigDecimal> nombre(Object cellule) {
        if (cellule instanceof BigDecimal valeur) {
            return Optional.of(valeur);
        }
        if (cellule instanceof Number valeur) {
            return lire(valeur.toString());
        }
        String texte = texte(cellule);
        if (texte == null) {
            return Optional.empty();
        }
        return lire(BLANCS_ET_EURO.matcher(texte).replaceAll("").replace(',', '.'));
    }

    /**
     * Pourcentage en fraction : {@code "67,0%"} → 0.670. Un nombre brut est déjà une fraction
     * (UNFORMATTED_VALUE renvoie 0.67).
     */
    public static Optional<BigDecimal> pourcentage(Object cellule) {
        if (cellule instanceof Number) {
            return nombre(cellule);
        }
        String texte = texte(cellule);
        if (texte == null) {
            return Optional.empty();
        }
        if (texte.endsWith("%")) {
            return nombre(texte.substring(0, texte.length() - 1)).map(v -> v.movePointLeft(2));
        }
        return nombre(texte);
    }

    /** Date jj/mm/aaaa (ou numéro de série Sheets). Vide si absente ou illisible. */
    public static Optional<LocalDate> date(Object cellule) {
        if (cellule instanceof Number serie) {
            return Optional.of(EPOQUE_SHEETS.plusDays(serie.longValue()));
        }
        String texte = texte(cellule);
        if (texte == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(texte, JJ_MM_AAAA));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static Optional<BigDecimal> lire(String texte) {
        try {
            return Optional.of(new BigDecimal(texte));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
