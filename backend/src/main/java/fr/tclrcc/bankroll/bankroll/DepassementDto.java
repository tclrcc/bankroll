package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;

import fr.tclrcc.bankroll.bankroll.domaine.Depassement;
import fr.tclrcc.bankroll.bankroll.domaine.TypeDepassement;

public record DepassementDto(TypeDepassement type, boolean bloquant, BigDecimal seuil, BigDecimal valeur) {

    public static DepassementDto de(Depassement d) {
        return new DepassementDto(d.type(), d.bloquant(), d.seuil(), d.valeur());
    }
}
