package fr.tclrcc.bankroll.bankroll.domaine;

import static fr.tclrcc.bankroll.bankroll.domaine.CalculBankrollTest.eur;
import static fr.tclrcc.bankroll.bankroll.domaine.CalculBankrollTest.mvt;
import static fr.tclrcc.bankroll.bankroll.domaine.CalculBankrollTest.ticket;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

class CadreDeMiseTest {

    /** Vendredi. */
    private static final LocalDate SOIREE = LocalDate.of(2026, 11, 27);
    private static final LimitesMise PLAFOND_30 = new LimitesMise(eur("30"), null, null, null);

    @Test
    void egaliteAuPlafondNEstPasUnDepassement() {
        List<TicketBankroll> deja = List.of(ticket(SOIREE, StatutTicket.EN_COURS, "20", false, null));

        assertThat(CadreDeMise.verifierTicket(PLAFOND_30, null, mise("10", false), deja)).isEmpty();
    }

    @Test
    void ticketsAnnulesExclusDuPlafondMaisRemboursesComptes() {
        List<TicketBankroll> annule = List.of(ticket(SOIREE, StatutTicket.ANNULE, "25", false, "0"));
        List<TicketBankroll> rembourse = List.of(ticket(SOIREE, StatutTicket.REMBOURSE, "25", false, "0"));

        assertThat(CadreDeMise.verifierTicket(PLAFOND_30, null, mise("10", false), annule)).isEmpty();
        assertThat(CadreDeMise.verifierTicket(PLAFOND_30, null, mise("10", false), rembourse))
                .extracting(Depassement::type).containsExactly(TypeDepassement.PLAFOND_SOIREE);
    }

    @Test
    void plafondNeCompteQueLaJourneeDeJeu() {
        List<TicketBankroll> veille = List.of(ticket(SOIREE.minusDays(1), StatutTicket.PERDU, "25", false, "-25"));

        assertThat(CadreDeMise.verifierTicket(PLAFOND_30, null, mise("10", false), veille)).isEmpty();
    }

    @Test
    void resteSoireeEstLePlafondMoinsLesMisesNonFreebetNonAnnuleesDeLaJournee() {
        List<TicketBankroll> tickets = List.of(
                ticket(SOIREE, StatutTicket.EN_COURS, "10", false, null),
                ticket(SOIREE, StatutTicket.PERDU, "5.50", false, "-5.50"),
                ticket(SOIREE, StatutTicket.REMBOURSE, "4", false, "0"), // compté : la mise a été engagée
                ticket(SOIREE, StatutTicket.ANNULE, "9", false, "0"), // annulé chez Betclic : ignoré
                ticket(SOIREE, StatutTicket.EN_COURS, "20", true, null), // freebet : ignoré
                ticket(SOIREE.minusDays(1), StatutTicket.PERDU, "8", false, "-8")); // autre journée

        assertThat(CadreDeMise.resteSoiree(PLAFOND_30, tickets, SOIREE)).isEqualByComparingTo("10.50");
    }

    @Test
    void resteSoireeNegatifQuandLePlafondEstDejaDepasseEtNullSansPlafond() {
        List<TicketBankroll> tickets = List.of(ticket(SOIREE, StatutTicket.EN_COURS, "35", false, null));

        assertThat(CadreDeMise.resteSoiree(PLAFOND_30, tickets, SOIREE)).isEqualByComparingTo("-5.00");
        assertThat(CadreDeMise.resteSoiree(LimitesMise.AUCUNE, tickets, SOIREE)).isNull();
    }

    @Test
    void aucuneLimiteConfiguree() {
        List<TicketBankroll> deja = List.of(ticket(SOIREE, StatutTicket.PERDU, "500", false, "-500"));

        assertThat(CadreDeMise.verifierTicket(LimitesMise.AUCUNE, null, mise("100", false), deja)).isEmpty();
    }

    @Test
    void stopLossHebdoAtteintAEgalite() {
        LimitesMise limites = new LimitesMise(null, eur("50"), null, null);
        List<TicketBankroll> semaine = List.of(
                ticket(LocalDate.of(2026, 11, 23), StatutTicket.PERDU, "30", false, "-30"), // lundi
                ticket(LocalDate.of(2026, 11, 25), StatutTicket.PERDU, "20", false, "-20"),
                ticket(LocalDate.of(2026, 11, 22), StatutTicket.PERDU, "40", false, "-40")); // dimanche d'avant

        assertThat(CadreDeMise.verifierTicket(limites, null, mise("5", false), semaine))
                .containsExactly(new Depassement(TypeDepassement.STOP_LOSS_HEBDO, eur("50"), eur("50.00")));
    }

    @Test
    void stopLossMensuelNetDesGainsEtHorsFreebetsEtEnCours() {
        LimitesMise limites = new LimitesMise(null, null, eur("40"), null);
        List<TicketBankroll> mois = List.of(
                ticket(LocalDate.of(2026, 11, 2), StatutTicket.PERDU, "60", false, "-60"),
                ticket(LocalDate.of(2026, 11, 5), StatutTicket.GAGNE, "10", false, "25"),
                ticket(LocalDate.of(2026, 11, 6), StatutTicket.PERDU, "50", true, "0"),
                ticket(LocalDate.of(2026, 11, 7), StatutTicket.EN_COURS, "50", false, null),
                ticket(LocalDate.of(2026, 10, 31), StatutTicket.PERDU, "100", false, "-100"));

        // Perte nette de novembre : 60 − 25 = 35 < 40.
        assertThat(CadreDeMise.stopLossAtteints(limites, SOIREE, mois)).isEmpty();
        assertThat(CadreDeMise.perteNette(mois, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .isEqualTo(eur("35.00"));
    }

    @Test
    void stopLossNeBloquePasUnFreebet() {
        LimitesMise limites = new LimitesMise(null, eur("10"), eur("10"), null);
        List<TicketBankroll> perdus = List.of(ticket(SOIREE, StatutTicket.PERDU, "50", false, "-50"));

        assertThat(CadreDeMise.verifierTicket(limites, null, mise("5", true), perdus)).isEmpty();
        assertThat(CadreDeMise.verifierTicket(limites, null, mise("5", false), perdus))
                .extracting(Depassement::type)
                .containsExactly(TypeDepassement.STOP_LOSS_HEBDO, TypeDepassement.STOP_LOSS_MENSUEL);
    }

    @Test
    void miseSuperieureACinqUnitesEstUnAvertissementNonBloquant() {
        List<Depassement> depassements = CadreDeMise.verifierTicket(LimitesMise.AUCUNE, eur("5.50"),
                mise("27.60", false), List.of());

        assertThat(depassements).containsExactly(
                new Depassement(TypeDepassement.MISE_SUPERIEURE_5_UNITES, eur("27.50"), eur("27.60")));
        assertThat(CadreDeMise.decider(depassements, false, null))
                .isEqualTo(new Decision.Autorisee(false, null, depassements));
    }

    @Test
    void cinqUnitesPilePasdAvertissement() {
        assertThat(CadreDeMise.verifierTicket(LimitesMise.AUCUNE, eur("5.50"), mise("27.50", false), List.of()))
                .isEmpty();
    }

    @Test
    void depassementAccepteGardeLesAvertissements() {
        List<Depassement> depassements = List.of(
                new Depassement(TypeDepassement.PLAFOND_SOIREE, eur("30"), eur("60")),
                new Depassement(TypeDepassement.MISE_SUPERIEURE_5_UNITES, eur("25"), eur("30")));

        assertThat(CadreDeMise.decider(depassements, true, " Cote énorme "))
                .isEqualTo(new Decision.Autorisee(true, "Cote énorme", List.of(depassements.get(1))));
        assertThat(CadreDeMise.decider(depassements, false, "Cote énorme"))
                .isEqualTo(new Decision.Refusee(List.of(depassements.getFirst())));
    }

    @Test
    void budgetDepotsDuMoisCalendaire() {
        LimitesMise limites = new LimitesMise(null, null, null, eur("100"));
        List<MouvementBankroll> mouvements = List.of(
                mvt(LocalDate.of(2026, 11, 3), TypeMouvement.DEPOT, "60"),
                mvt(LocalDate.of(2026, 11, 4), TypeMouvement.FREEBET_RECU, "50"),
                mvt(LocalDate.of(2026, 10, 30), TypeMouvement.DEPOT, "90"));

        assertThat(CadreDeMise.verifierDepot(limites, SOIREE, eur("40"), mouvements)).isEmpty();
        assertThat(CadreDeMise.verifierDepot(limites, SOIREE, eur("40.01"), mouvements))
                .containsExactly(new Depassement(TypeDepassement.BUDGET_DEPOT, eur("100"), eur("100.01")));
        assertThat(CadreDeMise.verifierDepot(LimitesMise.AUCUNE, SOIREE, eur("1000"), mouvements)).isEmpty();
    }

    // ---- SPEC §6 : stop-loss, période et bandeau permanent ----

    @Test
    void stopLossHebdoCouvreLundiADimancheEtRepartAZeroLeLundiSuivant() {
        LimitesMise limites = new LimitesMise(null, eur("50"), null, null);
        List<TicketBankroll> semaine = List.of(
                ticket(LocalDate.of(2026, 11, 23), StatutTicket.PERDU, "60", false, "-60")); // lundi

        // Dimanche 29/11 : la perte du lundi compte encore → bandeau actif jusqu'à la fin de la semaine.
        assertThat(CadreDeMise.stopLossAtteints(limites, LocalDate.of(2026, 11, 29), semaine))
                .extracting(Depassement::type).containsExactly(TypeDepassement.STOP_LOSS_HEBDO);
        // Lundi 30/11 : nouvelle semaine, le bandeau disparaît.
        assertThat(CadreDeMise.stopLossAtteints(limites, LocalDate.of(2026, 11, 30), semaine)).isEmpty();
    }

    @Test
    void stopLossMensuelRepartAZeroLePremierDuMoisSuivant() {
        LimitesMise limites = new LimitesMise(null, null, eur("50"), null);
        List<TicketBankroll> novembre = List.of(
                ticket(LocalDate.of(2026, 11, 30), StatutTicket.PERDU, "50", false, "-50"));

        assertThat(CadreDeMise.stopLossAtteints(limites, LocalDate.of(2026, 11, 30), novembre))
                .containsExactly(new Depassement(TypeDepassement.STOP_LOSS_MENSUEL, eur("50"), eur("50.00")));
        assertThat(CadreDeMise.stopLossAtteints(limites, LocalDate.of(2026, 12, 1), novembre)).isEmpty();
    }

    @Test
    void semaineAChevalSurDeuxMoisHebdoLesCompteTousMensuelSeulementLeMoisCourant() {
        LimitesMise limites = new LimitesMise(null, eur("50"), eur("40"), null);
        // Semaine du lundi 26/10 au dimanche 01/11.
        List<TicketBankroll> tickets = List.of(
                ticket(LocalDate.of(2026, 10, 28), StatutTicket.PERDU, "30", false, "-30"),
                ticket(LocalDate.of(2026, 11, 1), StatutTicket.PERDU, "25", false, "-25"));

        // Le 01/11 : hebdo = 55 ≥ 50 (atteint) ; mensuel = 25 < 40 (octobre ne compte pas).
        assertThat(CadreDeMise.stopLossAtteints(limites, LocalDate.of(2026, 11, 1), tickets))
                .extracting(Depassement::type).containsExactly(TypeDepassement.STOP_LOSS_HEBDO);
    }

    @Test
    void unFreebetGagneNeCompensePasLaPerteDuStopLoss() {
        LimitesMise limites = new LimitesMise(null, eur("20"), eur("20"), null);
        List<TicketBankroll> tickets = List.of(
                ticket(SOIREE, StatutTicket.PERDU, "25", false, "-25"),
                ticket(SOIREE, StatutTicket.GAGNE, "10", true, "30")); // gain freebet : hors stop-loss

        assertThat(CadreDeMise.perteNette(tickets, SOIREE, SOIREE)).isEqualTo(eur("25.00"));
        assertThat(CadreDeMise.stopLossAtteints(limites, SOIREE, tickets))
                .extracting(Depassement::type)
                .containsExactly(TypeDepassement.STOP_LOSS_HEBDO, TypeDepassement.STOP_LOSS_MENSUEL);
    }

    @Test
    void stopLossBloquantSansCaseEtMotifPuisAccepteAvecLesDeux() {
        LimitesMise limites = new LimitesMise(null, eur("20"), null, null);
        List<TicketBankroll> perdu = List.of(ticket(SOIREE, StatutTicket.PERDU, "25", false, "-25"));
        List<Depassement> depassements = CadreDeMise.verifierTicket(limites, null, mise("5", false), perdu);

        assertThat(CadreDeMise.decider(depassements, false, "revanche")).isInstanceOf(Decision.Refusee.class);
        assertThat(CadreDeMise.decider(depassements, true, "  ")).isInstanceOf(Decision.Refusee.class);
        assertThat(CadreDeMise.decider(depassements, true, "revanche"))
                .isEqualTo(new Decision.Autorisee(true, "revanche", List.of()));
    }

    @Test
    void lePlafondSoireeEtLeStopLossSeCumulentDansLaMemeReponse() {
        LimitesMise limites = new LimitesMise(eur("30"), eur("20"), null, null);
        List<TicketBankroll> deja = List.of(ticket(SOIREE, StatutTicket.PERDU, "25", false, "-25"));

        assertThat(CadreDeMise.verifierTicket(limites, null, mise("10", false), deja))
                .extracting(Depassement::type)
                .containsExactly(TypeDepassement.PLAFOND_SOIREE, TypeDepassement.STOP_LOSS_HEBDO);
    }

    @Test
    void budgetDepotsIgnoreRetraitsEtAjustementsEtSeVerifieAvecLeDepotSeul() {
        LimitesMise limites = new LimitesMise(null, null, null, eur("100"));
        List<MouvementBankroll> mouvements = List.of(
                mvt(LocalDate.of(2026, 11, 3), TypeMouvement.RETRAIT, "200"),
                mvt(LocalDate.of(2026, 11, 4), TypeMouvement.AJUSTEMENT, "300"));

        assertThat(CadreDeMise.verifierDepot(limites, SOIREE, eur("100"), mouvements)).isEmpty();
        assertThat(CadreDeMise.verifierDepot(limites, SOIREE, eur("100.01"), mouvements)).hasSize(1);
    }

    @Test
    void budgetDepotsDepassementEstBloquantEtDemandeLaCaseEtLeMotif() {
        LimitesMise limites = new LimitesMise(null, null, null, eur("50"));
        List<Depassement> depassements = CadreDeMise.verifierDepot(limites, SOIREE, eur("60"), List.of());

        assertThat(depassements).extracting(Depassement::bloquant).containsExactly(true);
        assertThat(CadreDeMise.decider(depassements, false, null)).isInstanceOf(Decision.Refusee.class);
        assertThat(CadreDeMise.decider(depassements, true, "recalage"))
                .isEqualTo(new Decision.Autorisee(true, "recalage", List.of()));
    }

    @Test
    void uneLimiteNulleOuNegativeEstRefuseeParLesLimites() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new LimitesMise(eur("0"), null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new LimitesMise(null, null, null, eur("-5")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static NouvelleMise mise(String montant, boolean freebet) {
        return new NouvelleMise(SOIREE, eur(montant), freebet);
    }
}
