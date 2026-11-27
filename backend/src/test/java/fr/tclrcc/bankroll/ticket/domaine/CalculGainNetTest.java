package fr.tclrcc.bankroll.ticket.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class CalculGainNetTest {

    @Test
    void enCoursNEstPasCompte() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.EN_COURS, "10", false, "2.00", null, null)))
                .isEmpty();
    }

    @Test
    void enCoursIgnoreUnGainCrediteDejaSaisi() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.EN_COURS, "10", false, "2.00", null, "20")))
                .isEmpty();
    }

    @Test
    void arrondiHalfUpUneSeuleFoisSurLeResultat() {
        // 3 × (2,555 − 1) = 4,665 → 4,67 ; 3 × (1,555 − 1) = 1,665 → 1,67
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.GAGNE, "3", false, "2.555", null, null)))
                .contains(new BigDecimal("4.67"));
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.GAGNE, "3", false, "1.555", null, null)))
                .contains(new BigDecimal("1.67"));
    }

    @Test
    void coteTresEleveeDeCombineGigaFun() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.GAGNE, "1", false, "250000.000", null, null)))
                .contains(new BigDecimal("249999.00"));
    }

    @Test
    void cashOutEnFreebetDonneLeMontantEncaisse() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.CASH_OUT, "10", true, "3.00", "6", null)))
                .contains(new BigDecimal("6.00"));
    }

    @Test
    void cashOutInferieurALaMiseDonneUnePerte() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.CASH_OUT, "10", false, "3.00", "4.20", null)))
                .contains(new BigDecimal("-5.80"));
    }

    @Test
    void cashOutSansMontantEstRefuse() {
        assertThatThrownBy(() -> reglement(StatutTicket.CASH_OUT, "10", false, "3.00", null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void gainCrediteSurUnFreebetEstLeGainNet() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.GAGNE, "10", true, "2.00", null, "9.50")))
                .contains(new BigDecimal("9.50"));
    }

    @Test
    void gainCrediteNulSurTicketPerdu() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.PERDU, "10", false, "2.00", null, "0")))
                .contains(new BigDecimal("-10.00"));
    }

    @Test
    void gainCreditePrimeAussiSurUnRembourse() {
        // Combiné « remboursé » où Betclic a finalement crédité un peu plus que la mise.
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.REMBOURSE, "10", false, "2.00", null, "10.40")))
                .contains(new BigDecimal("0.40"));
    }

    @Test
    void gainCrediteIgnorePourPerduCashOutEtAnnule() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.PERDU, "10", false, "2.00", null, "20")))
                .contains(new BigDecimal("-10.00"));
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.CASH_OUT, "10", false, "2.00", "15", "47.30")))
                .contains(new BigDecimal("5.00"));
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.ANNULE, "10", false, "2.00", null, "20")))
                .contains(new BigDecimal("0.00"));
    }

    @Test
    void annuleEtRembourseValentZero() {
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.ANNULE, "10", false, "2.00", null, null)))
                .contains(new BigDecimal("0.00"));
        assertThat(CalculGainNet.calculer(reglement(StatutTicket.REMBOURSE, "10", true, "2.00", null, null)))
                .contains(new BigDecimal("0.00"));
    }

    @Test
    void miseNulleOuCoteTropBasseRefusees() {
        assertThatThrownBy(() -> reglement(StatutTicket.GAGNE, "0", false, "2.00", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> reglement(StatutTicket.GAGNE, "10", false, "1.00", null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ReglementTicket reglement(StatutTicket statut, String mise, boolean freebet, String cote,
            String cashOut, String gainCredite) {
        return new ReglementTicket(statut, new BigDecimal(mise), freebet, new BigDecimal(cote),
                cashOut == null ? null : new BigDecimal(cashOut),
                gainCredite == null ? null : new BigDecimal(gainCredite));
    }
}
