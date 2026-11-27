package fr.tclrcc.bankroll.ticket.domaine;

import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.ANNULE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.EN_ATTENTE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.GAGNE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.PERDU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

class StatutDeriveTest {

    @Test
    void perduPrimeSurEnAttente() {
        assertThat(StatutDerive.deriver(StatutTicket.EN_COURS, List.of(EN_ATTENTE, PERDU)))
                .isEqualTo(StatutTicket.PERDU);
    }

    @Test
    void uneSelectionEnAttenteLaisseLeTicketEnCours() {
        assertThat(StatutDerive.deriver(StatutTicket.EN_COURS, List.of(GAGNE, EN_ATTENTE, ANNULE)))
                .isEqualTo(StatutTicket.EN_COURS);
    }

    @Test
    void gagneesEtAnnuleesDonnentGagne() {
        assertThat(StatutDerive.deriver(StatutTicket.EN_COURS, List.of(GAGNE, ANNULE)))
                .isEqualTo(StatutTicket.GAGNE);
    }

    @Test
    void annuleManuelConserve() {
        assertThat(StatutDerive.deriver(StatutTicket.ANNULE, List.of(GAGNE, GAGNE)))
                .isEqualTo(StatutTicket.ANNULE);
    }

    @Test
    void unStatutDeriveEstRecalcule() {
        // GAGNE n'est pas manuel : une correction de sélection le fait évoluer.
        assertThat(StatutDerive.deriver(StatutTicket.GAGNE, List.of(GAGNE, PERDU)))
                .isEqualTo(StatutTicket.PERDU);
        assertThat(StatutDerive.deriver(StatutTicket.REMBOURSE, List.of(GAGNE, EN_ATTENTE)))
                .isEqualTo(StatutTicket.EN_COURS);
    }

    @Test
    void ticketNeufSansStatut() {
        assertThat(StatutDerive.deriver(null, List.of(EN_ATTENTE))).isEqualTo(StatutTicket.EN_COURS);
    }

    @Test
    void depuisSelectionsIgnoreLeStatutManuel() {
        assertThat(StatutDerive.depuisSelections(List.of(GAGNE, GAGNE))).isEqualTo(StatutTicket.GAGNE);
    }

    @Test
    void aucuneSelectionRefusee() {
        assertThatThrownBy(() -> StatutDerive.deriver(StatutTicket.EN_COURS, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
