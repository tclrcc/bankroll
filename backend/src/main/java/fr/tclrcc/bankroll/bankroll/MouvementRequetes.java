package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;
import java.time.LocalDate;

import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class MouvementRequetes {

    private MouvementRequetes() {
    }

    /**
     * @param montant {@code > 0}, sauf pour un AJUSTEMENT où il est signé et non nul
     * @param depassementAccepte uniquement pour un DEPOT qui dépasse le budget mensuel (SPEC §6)
     */
    public record Creation(
            @NotNull LocalDate date,
            @NotNull TypeMouvement type,
            @NotNull BigDecimal montant,
            @Size(max = 500) String commentaire,
            boolean depassementAccepte,
            @Size(max = 500) String motifDepassement) {
    }

    public record Modification(
            @NotNull LocalDate date,
            @NotNull TypeMouvement type,
            @NotNull BigDecimal montant,
            @Size(max = 500) String commentaire,
            boolean depassementAccepte,
            @Size(max = 500) String motifDepassement) {
    }
}
