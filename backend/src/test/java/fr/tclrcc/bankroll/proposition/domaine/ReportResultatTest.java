package fr.tclrcc.bankroll.proposition.domaine;

import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.ANNULE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.EN_ATTENTE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.GAGNE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.PERDU;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReportResultatTest {

    @Test
    void enAttenteRecoitLeResultatDuJournal() {
        assertThat(ReportResultat.aAppliquer(EN_ATTENTE, false, ResultatProposition.GAGNE)).contains(GAGNE);
        assertThat(ReportResultat.aAppliquer(EN_ATTENTE, false, ResultatProposition.PERDU)).contains(PERDU);
        assertThat(ReportResultat.aAppliquer(EN_ATTENTE, false, ResultatProposition.REMBOURSE)).contains(ANNULE);
    }

    @Test
    void importeGPuisJournalPDonnePerdu() {
        assertThat(ReportResultat.aAppliquer(GAGNE, true, ResultatProposition.PERDU)).contains(PERDU);
    }

    @Test
    void importeGCorrigeALaMainPuisJournalPInchange() {
        // Import G → GAGNE (importé) ; Tony corrige en ANNULE (resultatImporte = false) ; le journal passe à P.
        assertThat(ReportResultat.aAppliquer(ANNULE, false, ResultatProposition.PERDU)).isEmpty();
    }

    @Test
    void propositionRevenueEnAttenteNeChangeRien() {
        assertThat(ReportResultat.aAppliquer(GAGNE, true, ResultatProposition.EN_ATTENTE)).isEmpty();
        assertThat(ReportResultat.aAppliquer(EN_ATTENTE, false, ResultatProposition.EN_ATTENTE)).isEmpty();
    }

    @Test
    void resultatIdentiqueRienAChanger() {
        assertThat(ReportResultat.aAppliquer(GAGNE, true, ResultatProposition.GAGNE)).isEmpty();
    }

    @Test
    void codesDuJournal() {
        assertThat(ResultatProposition.depuisCode(" g ")).isEqualTo(ResultatProposition.GAGNE);
        assertThat(ResultatProposition.depuisCode("P")).isEqualTo(ResultatProposition.PERDU);
        assertThat(ResultatProposition.depuisCode("R")).isEqualTo(ResultatProposition.REMBOURSE);
        assertThat(ResultatProposition.depuisCode("")).isEqualTo(ResultatProposition.EN_ATTENTE);
        assertThat(ResultatProposition.depuisCode("?")).isEqualTo(ResultatProposition.EN_ATTENTE);
        assertThat(ResultatProposition.depuisCode(null)).isEqualTo(ResultatProposition.EN_ATTENTE);
    }
}
