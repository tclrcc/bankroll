package fr.tclrcc.bankroll.commun.domaine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Objects;

/**
 * Règles d'arrondi (SPEC §2) : euros à 2 décimales, cotes stockées à 3 décimales, toujours HALF_UP.
 * Les calculs se font en précision exacte ; on n'arrondit qu'une fois, sur le résultat.
 */
public final class Montants {

    public static final RoundingMode ARRONDI = RoundingMode.HALF_UP;
    public static final int DECIMALES_EUROS = 2;
    public static final int DECIMALES_COTE_STOCKEE = 3;
    public static final int DECIMALES_COTE_AFFICHEE = 2;

    /** Zéro euro, à l'échelle des montants. */
    public static final BigDecimal ZERO = new BigDecimal("0.00");

    private Montants() {
    }

    public static BigDecimal euros(BigDecimal valeur) {
        return Objects.requireNonNull(valeur, "montant").setScale(DECIMALES_EUROS, ARRONDI);
    }

    public static BigDecimal eurosOuNull(BigDecimal valeur) {
        return valeur == null ? null : euros(valeur);
    }

    public static BigDecimal cote(BigDecimal valeur) {
        return Objects.requireNonNull(valeur, "cote").setScale(DECIMALES_COTE_STOCKEE, ARRONDI);
    }

    public static BigDecimal coteOuNull(BigDecimal valeur) {
        return valeur == null ? null : cote(valeur);
    }

    /** Somme exacte, ramenée à l'échelle des euros. */
    public static BigDecimal somme(Collection<BigDecimal> valeurs) {
        return euros(valeurs.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
