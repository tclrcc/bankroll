package fr.tclrcc.bankroll.bankroll.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.parametres.domaine.ModeUnite;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

class CalculBankrollTest {

    private static final LocalDate OCT = LocalDate.of(2026, 10, 20);
    private static final LocalDate NOV = LocalDate.of(2026, 11, 10);

    @Test
    void bankrollCouranteAvecTousLesMouvements() {
        List<MouvementBankroll> mouvements = List.of(
                mvt(OCT, TypeMouvement.DEPOT, "100"),
                mvt(OCT, TypeMouvement.RETRAIT, "30"),
                mvt(NOV, TypeMouvement.AJUSTEMENT, "-2.40"),
                mvt(NOV, TypeMouvement.FREEBET_RECU, "10"));
        List<TicketBankroll> tickets = List.of(
                ticket(NOV, StatutTicket.GAGNE, "10", false, "8.50"),
                ticket(NOV, StatutTicket.PERDU, "5", false, "-5"),
                ticket(NOV, StatutTicket.EN_COURS, "7", false, null),
                ticket(NOV, StatutTicket.EN_COURS, "4", true, null));

        EtatBankroll etat = CalculBankroll.etat(eur("200"), mouvements, tickets);

        // 200 + 100 − 30 − 2,40 + 8,50 − 5 = 271,10
        assertThat(etat.courante()).isEqualTo(eur("271.10"));
        assertThat(etat.misesEngagees()).isEqualTo(eur("7.00"));
        assertThat(etat.disponible()).isEqualTo(eur("264.10"));
        assertThat(etat.soldeFreebet()).isEqualTo(eur("6.00"));
    }

    @Test
    void freebetAnnuleRecrediteMaisFreebetPerduDeduit() {
        List<MouvementBankroll> mouvements = List.of(mvt(OCT, TypeMouvement.FREEBET_RECU, "20"));
        List<TicketBankroll> tickets = List.of(
                ticket(NOV, StatutTicket.ANNULE, "5", true, "0"),
                ticket(NOV, StatutTicket.PERDU, "5", true, "0"));

        assertThat(CalculBankroll.soldeFreebet(mouvements, tickets)).isEqualTo(eur("15.00"));
    }

    @Test
    void bankrollAvantLePremierDuMois() {
        LocalDate premierNov = LocalDate.of(2026, 11, 1);
        List<MouvementBankroll> mouvements = List.of(mvt(OCT, TypeMouvement.DEPOT, "50"),
                mvt(NOV, TypeMouvement.DEPOT, "50"));
        List<TicketBankroll> tickets = List.of(
                ticket(LocalDate.of(2026, 10, 31), StatutTicket.GAGNE, "10", false, "13"),
                ticket(premierNov, StatutTicket.PERDU, "10", false, "-10"));

        assertThat(CalculBankroll.bankrollAvant(premierNov, eur("200"), mouvements, tickets))
                .isEqualTo(eur("263.00"));
    }

    @Test
    void uniteFixe() {
        assertThat(CalculBankroll.unite(ModeUnite.FIXE, new BigDecimal("5"), null)).isEqualTo(eur("5.00"));
    }

    @Test
    void uniteArrondieAuDemiEuroLePlusProche() {
        assertThat(CalculBankroll.arrondiDemiEuro(new BigDecimal("5.25"))).isEqualTo(eur("5.50"));
        assertThat(CalculBankroll.arrondiDemiEuro(new BigDecimal("5.24"))).isEqualTo(eur("5.00"));
        assertThat(CalculBankroll.arrondiDemiEuro(new BigDecimal("5.75"))).isEqualTo(eur("6.00"));
        assertThat(CalculBankroll.arrondiDemiEuro(new BigDecimal("5.74"))).isEqualTo(eur("5.50"));
        assertThat(CalculBankroll.arrondiDemiEuro(new BigDecimal("0.20"))).isEqualTo(eur("0.00"));
    }

    @Test
    void uniteJamaisNegative() {
        assertThat(CalculBankroll.unite(ModeUnite.POURCENTAGE, new BigDecimal("2"), eur("-150")))
                .isEqualTo(eur("0.00"));
    }

    @Test
    void ticketRegleSansGainNetRefuse() {
        assertThatThrownBy(() -> ticket(NOV, StatutTicket.GAGNE, "10", false, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void montantDeMouvementInvalide() {
        assertThatThrownBy(() -> mvt(NOV, TypeMouvement.DEPOT, "-10")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> mvt(NOV, TypeMouvement.AJUSTEMENT, "0")).isInstanceOf(IllegalArgumentException.class);
    }

    static MouvementBankroll mvt(LocalDate date, TypeMouvement type, String montant) {
        return new MouvementBankroll(date, type, new BigDecimal(montant));
    }

    static TicketBankroll ticket(LocalDate journee, StatutTicket statut, String mise, boolean freebet, String gain) {
        return new TicketBankroll(journee, statut, new BigDecimal(mise), freebet,
                gain == null ? null : new BigDecimal(gain));
    }

    static BigDecimal eur(String montant) {
        return new BigDecimal(montant).setScale(2);
    }
}
