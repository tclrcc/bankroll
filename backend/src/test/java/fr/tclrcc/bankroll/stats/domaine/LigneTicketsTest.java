package fr.tclrcc.bankroll.stats.domaine;

import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.G;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.J;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.P;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.freebet;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.simple;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.ticket;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

class LigneTicketsTest {

    @Test
    void roiEstLeGainNetSurLesMisesEtLeTauxExclutLesRembourses() {
        List<TicketStat> tickets = List.of(
                simple(StatutTicket.GAGNE, "10", "8.50", G),
                simple(StatutTicket.PERDU, "10", "-10", P),
                simple(StatutTicket.CASH_OUT, "10", "4", G),
                simple(StatutTicket.REMBOURSE, "10", "0", StatsFixtures.A));

        LigneTickets l = LigneTickets.de("Total", tickets);

        assertThat(l.nbTickets()).isEqualTo(4);
        assertThat(l.mises()).isEqualByComparingTo("40.00");
        assertThat(l.gainNet()).isEqualByComparingTo("2.50");
        assertThat(l.roi()).isEqualByComparingTo("0.0625"); // 2,5 / 40
        assertThat(l.tauxReussite()).isEqualByComparingTo("0.3333"); // 1 gagné sur gagné + perdu + cash out
    }

    @Test
    void roiEtTauxArrondisAQuatreDecimalesHalfUp() {
        // 1 / 8 = 0,125 exactement ; 1 / 3 → 0,3333 ; 2 / 3 → 0,6667 (HALF_UP).
        TicketStat gagne = simple(StatutTicket.GAGNE, "3", "2", G);
        TicketStat perdu = simple(StatutTicket.PERDU, "5", "-5", P);

        LigneTickets l = LigneTickets.de("x", List.of(gagne, perdu, perdu));

        assertThat(l.tauxReussite()).isEqualByComparingTo("0.3333");
        assertThat(l.roi()).isEqualByComparingTo("-0.6154"); // −8 / 13 = −0,61538…
        assertThat(LigneTickets.de("x", List.of(gagne, gagne, perdu)).tauxReussite()).isEqualByComparingTo("0.6667");
        assertThat(LigneTickets.de("x", List.of(
                simple(StatutTicket.GAGNE, "8", "1", G))).roi()).isEqualByComparingTo("0.1250");
    }

    @Test
    void ensembleVideOuSansTicketDecisifDonneDesRatiosNuls() {
        LigneTickets vide = LigneTickets.de("x", List.of());
        assertThat(vide.nbTickets()).isZero();
        assertThat(vide.mises()).isEqualByComparingTo("0.00");
        assertThat(vide.roi()).isNull();
        assertThat(vide.tauxReussite()).isNull();

        LigneTickets remboursesSeuls = LigneTickets.de("x", List.of(simple(StatutTicket.REMBOURSE, "10", "0", StatsFixtures.A)));
        assertThat(remboursesSeuls.roi()).isEqualByComparingTo("0.0000");
        assertThat(remboursesSeuls.tauxReussite()).as("aucun ticket gagné, perdu ou cashé").isNull();
    }

    @Test
    void refuseLesTicketsHorsPerimetre() {
        assertThatThrownBy(() -> LigneTickets.de("x", List.of(simple(StatutTicket.EN_COURS, "10", null, StatsFixtures.W))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LigneTickets.de("x", List.of(freebet(StatutTicket.GAGNE, "10", "10", G))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void perimetreEcarteEnCoursAnnulesEtFreebetsEtRespecteLesBornesIncluses() {
        TicketStat veille = ticket(J.minusDays(1), StatutTicket.PERDU, "10", "-10", StatsFixtures.sel(P));
        TicketStat debut = ticket(J, StatutTicket.PERDU, "10", "-10", StatsFixtures.sel(P));
        TicketStat fin = ticket(J.plusDays(2), StatutTicket.GAGNE, "10", "5", StatsFixtures.sel(G));
        TicketStat apres = ticket(J.plusDays(3), StatutTicket.GAGNE, "10", "5", StatsFixtures.sel(G));
        List<TicketStat> tous = List.of(veille, debut, fin, apres,
                simple(StatutTicket.EN_COURS, "10", null, StatsFixtures.W),
                simple(StatutTicket.ANNULE, "10", "0", StatsFixtures.A),
                freebet(StatutTicket.GAGNE, "10", "10", G));
        LocalDate du = J;
        LocalDate au = J.plusDays(2);

        // Les EN_COURS, ANNULE et freebet (tous du jour J) sont écartés ; les bornes du et au sont incluses.
        assertThat(PerimetreStats.reglesHorsFreebet(tous, du, au)).containsExactly(debut, fin);
        assertThat(PerimetreStats.reglesHorsFreebet(tous, null, null)).containsExactly(veille, debut, fin, apres);
        assertThat(PerimetreStats.freebetsRegles(tous, du, au)).hasSize(1);
        assertThat(BilanFreebets.de(PerimetreStats.freebetsRegles(tous, du, au)).gainNet()).isEqualByComparingTo("10.00");
    }
}
