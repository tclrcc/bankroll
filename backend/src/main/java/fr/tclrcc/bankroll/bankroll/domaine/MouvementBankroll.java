package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/**
 * Mouvement vu par les calculs de bankroll.
 *
 * @param montant {@code > 0}, sauf pour un AJUSTEMENT où il est signé et non nul
 */
public record MouvementBankroll(LocalDate date, TypeMouvement type, BigDecimal montant) {

    public MouvementBankroll {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(montant, "montant");
        montant = Montants.euros(montant);
        if (type == TypeMouvement.AJUSTEMENT ? montant.signum() == 0 : montant.signum() <= 0) {
            throw new IllegalArgumentException("Montant invalide pour " + type + " : " + montant);
        }
    }
}
