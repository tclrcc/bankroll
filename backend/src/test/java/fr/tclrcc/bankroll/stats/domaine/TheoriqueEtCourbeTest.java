package fr.tclrcc.bankroll.stats.domaine;

import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.eur;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

class TheoriqueEtCourbeTest {

    private static final LocalDate NOV = LocalDate.of(2026, 11, 5);
    private static final LocalDate DEC = LocalDate.of(2026, 12, 5);
    private static final LigneTickets REEL = LigneTickets.de("Total", List.of());

    private static PropositionStat prop(LocalDate date, String statut, String cote, ResultatProposition resultat) {
        return new PropositionStat(date, statut, cote == null ? null : eur(cote), resultat);
    }

    private static ComparaisonTheorique theorique(List<PropositionStat> propositions, Function<LocalDate, BigDecimal> unite) {
        return ComparaisonTheorique.calculer(propositions, null, null, unite, REEL);
    }

    @Test
    void gagneAuneCoteMoinsUnePerduMoinsUnUneRembourseZero() {
        ComparaisonTheorique c = theorique(List.of(
                prop(NOV, "Principal", "1.85", ResultatProposition.GAGNE),
                prop(NOV, "Principal", "2.50", ResultatProposition.PERDU),
                prop(NOV, "Principal", "1.40", ResultatProposition.REMBOURSE)), d -> eur("10"));

        // Unité 10 € : +8,50 − 10,00 + 0 = −1,50 sur 30 € misés → ROI −0,0500.
        assertThat(c.nbPropositions()).isEqualTo(3);
        assertThat(c.gainTheorique()).isEqualByComparingTo("-1.50");
        assertThat(c.mises()).isEqualByComparingTo("30.00");
        assertThat(c.roiTheorique()).isEqualByComparingTo("-0.0500");
    }

    @Test
    void statutPrincipalReconnuSansCasseNiAccentEtLesAutresExclus() {
        ComparaisonTheorique c = theorique(List.of(
                prop(NOV, " PRINCIPAL ", "2.00", ResultatProposition.GAGNE),
                prop(NOV, "principal", "2.00", ResultatProposition.GAGNE),
                prop(NOV, "Principale", "2.00", ResultatProposition.GAGNE),
                prop(NOV, "Alternative", "2.00", ResultatProposition.GAGNE),
                prop(NOV, null, "2.00", ResultatProposition.GAGNE),
                prop(NOV, "Principal", null, ResultatProposition.GAGNE),
                prop(NOV, "Principal", "2.00", ResultatProposition.EN_ATTENTE)), d -> eur("5"));

        assertThat(c.nbPropositions()).isEqualTo(2);
        assertThat(c.gainTheorique()).isEqualByComparingTo("10.00");
    }

    @Test
    void lUniteEstCelleDuMoisDeLaProposition() {
        // Mode pourcentage : 5 € en novembre, 5,50 € en décembre.
        Function<LocalDate, BigDecimal> unite = d -> d.getMonthValue() == 11 ? eur("5.00") : eur("5.50");

        ComparaisonTheorique c = theorique(List.of(
                prop(NOV, "Principal", "2.00", ResultatProposition.GAGNE),
                prop(DEC, "Principal", "2.00", ResultatProposition.PERDU)), unite);

        assertThat(c.gainTheorique()).isEqualByComparingTo("-0.50"); // +5,00 − 5,50
        assertThat(c.mises()).isEqualByComparingTo("10.50");
    }

    @Test
    void chaqueGainEstArrondiAuCentimeHalfUp() {
        // 5,50 € × 0,333 = 1,8315 → 1,83 ; 5,50 € × 0,335 = 1,8425 → 1,84.
        ComparaisonTheorique c = theorique(List.of(
                prop(NOV, "Principal", "1.333", ResultatProposition.GAGNE),
                prop(NOV, "Principal", "1.335", ResultatProposition.GAGNE)), d -> eur("5.50"));

        assertThat(c.gainTheorique()).isEqualByComparingTo("3.67");
    }

    @Test
    void periodeBorneesIncluesEtEcartAvecLeReel() {
        List<TicketStat> tickets = List.of(StatsFixtures.simple(StatutTicket.GAGNE, "10", "20", StatsFixtures.G));
        LigneTickets reel = LigneTickets.de("Total", tickets); // +20 € sur 10 € : ROI 2,0000
        ComparaisonTheorique c = ComparaisonTheorique.calculer(List.of(
                prop(LocalDate.of(2026, 11, 1), "Principal", "2.00", ResultatProposition.GAGNE),
                prop(LocalDate.of(2026, 11, 30), "Principal", "2.00", ResultatProposition.PERDU),
                prop(LocalDate.of(2026, 12, 1), "Principal", "2.00", ResultatProposition.GAGNE),
                prop(LocalDate.of(2026, 10, 31), "Principal", "2.00", ResultatProposition.GAGNE)),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), d -> eur("5"), reel);

        assertThat(c.nbPropositions()).isEqualTo(2);
        assertThat(c.gainTheorique()).isEqualByComparingTo("0.00");
        assertThat(c.roiTheorique()).isEqualByComparingTo("0.0000");
        assertThat(c.gainReel()).isEqualByComparingTo("20.00");
        assertThat(c.roiReel()).isEqualByComparingTo("2.0000");
        assertThat(c.ecart()).isEqualByComparingTo("20.00");
    }

    @Test
    void sansProposition_lesRatiosTheoriquesSontNuls() {
        ComparaisonTheorique c = theorique(List.of(), d -> eur("5"));

        assertThat(c.nbPropositions()).isZero();
        assertThat(c.roiTheorique()).isNull();
        assertThat(c.gainTheorique()).isEqualByComparingTo("0.00");
    }

    // ---- courbe ----

    private static MouvementBankroll depot(String date, String montant) {
        return new MouvementBankroll(LocalDate.parse(date), TypeMouvement.DEPOT, eur(montant));
    }

    private static TicketBankroll regle(String jour, StatutTicket statut, String mise, String gain, boolean freebet) {
        return new TicketBankroll(LocalDate.parse(jour), statut, eur(mise), freebet, gain == null ? null : eur(gain));
    }

    @Test
    void courbeUnPointParJourneeAvecEvenementEtLesEnCoursIgnores() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"),
                List.of(depot("2026-11-02", "50")),
                List.of(regle("2026-11-02", StatutTicket.PERDU, "10", "-10", false),
                        regle("2026-11-02", StatutTicket.GAGNE, "5", "7.5", false),
                        regle("2026-11-04", StatutTicket.GAGNE, "5", "10", true),
                        regle("2026-11-05", StatutTicket.EN_COURS, "20", null, false)),
                null, null);

        assertThat(c.depart()).isEqualByComparingTo("200.00");
        assertThat(c.points()).extracting(CourbeBankroll.Point::date)
                .containsExactly(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-04"));
        // 02/11 : 200 + 50 − 10 + 7,50 = 247,50 ; 04/11 : le gain du freebet (+10) compte dans la bankroll.
        assertThat(c.points().get(0).bankroll()).isEqualByComparingTo("247.50");
        assertThat(c.points().get(1).bankroll()).isEqualByComparingTo("257.50");
    }

    @Test
    void courbeAvecPeriodeCommenceALaBankrollDeLaVeille() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"), List.of(depot("2026-10-30", "100")),
                List.of(regle("2026-11-03", StatutTicket.PERDU, "10", "-10", false),
                        regle("2026-11-20", StatutTicket.GAGNE, "10", "10", false)),
                LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-10"));

        assertThat(c.depart()).isEqualByComparingTo("300.00");
        assertThat(c.points()).hasSize(1);
        assertThat(c.points().getFirst().bankroll()).isEqualByComparingTo("290.00");
    }

    @Test
    void courbeSansAucunEvenement() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"), List.of(), List.of(), null, null);

        assertThat(c.depart()).isEqualByComparingTo("200.00");
        assertThat(c.points()).isEmpty();
    }

    @Test
    void courbeSansPeriodePartDeLaDateDebutAvecLeCapitalInitial() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"), List.of(),
                List.of(regle("2026-11-10", StatutTicket.PERDU, "10", "-10", false)),
                LocalDate.parse("2026-11-01"), null, null);

        // Départ = capital initial à la date de début, même si le premier événement est dix jours plus tard.
        assertThat(c.depart()).isEqualByComparingTo("200.00");
        assertThat(c.points()).hasSize(1);
        assertThat(c.points().getFirst().bankroll()).isEqualByComparingTo("190.00");
    }

    @Test
    void courbeSansPeriodeIgnoreLesPointsAvantLaDateDebut() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"), List.of(depot("2026-10-20", "100")),
                List.of(regle("2026-10-25", StatutTicket.PERDU, "10", "-10", false),
                        regle("2026-11-03", StatutTicket.GAGNE, "10", "10", false)),
                LocalDate.parse("2026-11-01"), null, null);

        assertThat(c.depart()).isEqualByComparingTo("290.00");
        assertThat(c.points()).extracting(CourbeBankroll.Point::date).containsExactly(LocalDate.parse("2026-11-03"));
        assertThat(c.points().getFirst().bankroll()).isEqualByComparingTo("300.00");
    }

    @Test
    void courbeAvecPeriodePrimeSurLaDateDebut() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"), List.of(),
                List.of(regle("2026-11-03", StatutTicket.PERDU, "10", "-10", false)),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-11-02"), null);

        assertThat(c.depart()).isEqualByComparingTo("200.00");
        assertThat(c.points()).hasSize(1);
    }

    @Test
    void courbeSansDateDebutNiPeriodePartDuPremierEvenement() {
        CourbeBankroll c = CourbeBankroll.calculer(eur("200"), List.of(depot("2026-11-02", "50")), List.of(),
                null, null, null);

        assertThat(c.depart()).isEqualByComparingTo("200.00");
        assertThat(c.points().getFirst().date()).isEqualTo(LocalDate.parse("2026-11-02"));
    }
}
