package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Une règle du cadre de mise franchie.
 *
 * @param seuil  la limite configurée (ou 5 unités)
 * @param valeur le montant constaté (mises cumulées avec la nouvelle, perte nette, dépôts du mois, mise)
 */
public record Depassement(TypeDepassement type, BigDecimal seuil, BigDecimal valeur) {

    public Depassement {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(seuil, "seuil");
        Objects.requireNonNull(valeur, "valeur");
    }

    public boolean bloquant() {
        return type.bloquant();
    }
}
