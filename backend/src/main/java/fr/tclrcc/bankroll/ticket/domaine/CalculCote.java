package fr.tclrcc.bankroll.ticket.domaine;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/** Cote pré-remplie (SPEC §5.4) et cote estimée après annulation (SPEC §5.3). */
public final class CalculCote {

    private CalculCote() {
    }

    /**
     * Produit exact des cotes des sélections, arrondi une seule fois à 2 décimales HALF_UP.
     * Valeur proposée à la saisie ; c'est la cote saisie par Tony qui est enregistrée.
     */
    public static BigDecimal preRemplie(List<BigDecimal> cotes) {
        if (cotes == null || cotes.isEmpty()) {
            throw new IllegalArgumentException("Au moins une cote");
        }
        BigDecimal produit = cotes.stream()
                .map(c -> Objects.requireNonNull(c, "cote"))
                .reduce(BigDecimal.ONE, BigDecimal::multiply);
        return produit.setScale(Montants.DECIMALES_COTE_AFFICHEE, Montants.ARRONDI);
    }

    /**
     * Cote recalculée quand des sélections sont annulées : {@code coteFinale / Π(cotes annulées)}, 2 décimales HALF_UP.
     * C'est une approximation (un boost peut changer) : l'appelant l'affiche comme « estimée » et ne l'applique jamais
     * d'office.
     *
     * @return vide si aucune sélection n'est annulée
     */
    public static Optional<BigDecimal> estimeeApresAnnulation(BigDecimal coteFinale, List<CoteResultat> selections) {
        Objects.requireNonNull(coteFinale, "coteFinale");
        List<BigDecimal> annulees = selections.stream()
                .filter(s -> s.resultat() == ResultatSelection.ANNULE)
                .map(CoteResultat::cote)
                .toList();
        if (annulees.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal produit = annulees.stream().reduce(BigDecimal.ONE, BigDecimal::multiply);
        return Optional.of(coteFinale.divide(produit, Montants.DECIMALES_COTE_AFFICHEE, Montants.ARRONDI));
    }
}
