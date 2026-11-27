package fr.tclrcc.bankroll.parametres;

import java.math.BigDecimal;
import java.time.LocalDate;

import fr.tclrcc.bankroll.parametres.domaine.ModeUnite;

/** Réponse de {@code GET /api/parametres} : {@code { configure: false }} tant que rien n'est enregistré. */
public sealed interface ParametresReponse {

    boolean configure();

    record NonConfigures(boolean configure) implements ParametresReponse {
        public NonConfigures() {
            this(false);
        }
    }

    record Configures(boolean configure, BigDecimal capitalInitial, LocalDate dateDebut, ModeUnite modeUnite, BigDecimal valeurUnite,
            BigDecimal budgetDepotMensuel, BigDecimal plafondSoiree, BigDecimal stopLossMensuel,
            BigDecimal stopLossHebdo) implements ParametresReponse {

        static Configures de(Parametres p) {
            return new Configures(true, p.getCapitalInitial(), p.getDateDebut(), p.getModeUnite(), p.getValeurUnite(),
                    p.getBudgetDepotMensuel(), p.getPlafondSoiree(), p.getStopLossMensuel(), p.getStopLossHebdo());
        }
    }
}
