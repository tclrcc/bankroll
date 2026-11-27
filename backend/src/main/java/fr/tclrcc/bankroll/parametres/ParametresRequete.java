package fr.tclrcc.bankroll.parametres;

import java.math.BigDecimal;
import java.time.LocalDate;

import fr.tclrcc.bankroll.parametres.domaine.ModeUnite;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** Corps de {@code PUT /api/parametres} (SPEC §4.1). Une limite absente n'est pas appliquée. */
public record ParametresRequete(
        @NotNull @PositiveOrZero BigDecimal capitalInitial,
        @NotNull LocalDate dateDebut,
        @NotNull ModeUnite modeUnite,
        @NotNull @Positive BigDecimal valeurUnite,
        @Positive BigDecimal budgetDepotMensuel,
        @Positive BigDecimal plafondSoiree,
        @Positive BigDecimal stopLossMensuel,
        @Positive BigDecimal stopLossHebdo) {
}
