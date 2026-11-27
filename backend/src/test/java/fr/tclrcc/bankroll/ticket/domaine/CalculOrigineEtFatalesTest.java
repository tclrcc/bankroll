package fr.tclrcc.bankroll.ticket.domaine;

import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.ANNULE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.GAGNE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.PERDU;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

class CalculOrigineEtFatalesTest {

    @Test
    void origineSkillPersoMixte() {
        assertThat(CalculOrigine.calculer(List.of(true, true))).isEqualTo(Origine.SKILL);
        assertThat(CalculOrigine.calculer(List.of(false))).isEqualTo(Origine.PERSO);
        assertThat(CalculOrigine.calculer(List.of(true, false, true))).isEqualTo(Origine.MIXTE);
    }

    @Test
    void unSimplePerduNAPasDeFataleSeule() {
        assertThat(SelectionsFatales.fataleSeule(StatutTicket.PERDU, List.of(PERDU), Function.identity())).isEmpty();
    }

    @Test
    void pasDeFataleSeuleSiLeTicketNEstPasPerdu() {
        // Cash out posé alors qu'une sélection était déjà perdue : on ne compte pas.
        assertThat(SelectionsFatales.fataleSeule(StatutTicket.CASH_OUT, List.of(GAGNE, PERDU), Function.identity()))
                .isEmpty();
    }

    @Test
    void lesAnnuleesNEmpechentPasLaFataleSeule() {
        assertThat(SelectionsFatales.fataleSeule(StatutTicket.PERDU, List.of(ANNULE, PERDU, GAGNE),
                Function.identity())).contains(PERDU);
    }
}
