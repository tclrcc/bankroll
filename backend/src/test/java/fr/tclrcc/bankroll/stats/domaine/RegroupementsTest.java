package fr.tclrcc.bankroll.stats.domaine;

import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.A;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.G;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.J;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.P;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.W;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.avec;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.joueur;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.liee;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.sel;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.simple;
import static fr.tclrcc.bankroll.stats.domaine.StatsFixtures.ticket;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.Ressenti;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

class RegroupementsTest {

    // ---- par ticket ----

    @Test
    void nombreDeSelectionsPlafonneA5Plus() {
        List<TicketStat> tickets = List.of(
                simple(StatutTicket.GAGNE, "10", "5", G),
                ticket(J, StatutTicket.PERDU, "5", "-5", sel(G), sel(P)),
                ticket(J, StatutTicket.PERDU, "5", "-5", sel(G), sel(G), sel(P), sel(G)),
                ticket(J, StatutTicket.GAGNE, "2", "9", sel(G), sel(G), sel(G), sel(G), sel(G)),
                ticket(J, StatutTicket.GAGNE, "2", "30", sel(G), sel(G), sel(G), sel(G), sel(G), sel(G), sel(G)));

        List<LigneTickets> lignes = RegroupementTickets.parNombreSelections(tickets);

        assertThat(lignes).extracting(LigneTickets::cle).containsExactly("1", "2", "4", "5+");
        assertThat(lignes.get(3).nbTickets()).isEqualTo(2);
        assertThat(lignes.get(3).mises()).isEqualByComparingTo("4.00");
        assertThat(lignes.get(3).gainNet()).isEqualByComparingTo("39.00");
    }

    @Test
    void categoriesDansLOrdreDeLaListeEtNonAlphabetique() {
        TicketStat fun = avec(simple(StatutTicket.PERDU, "5", "-5", P), "Fun", 3, Origine.PERSO, null);
        TicketStat confiance = avec(simple(StatutTicket.GAGNE, "5", "5", G), "Confiance", 1, Origine.PERSO, null);
        TicketStat autre = avec(simple(StatutTicket.GAGNE, "5", "5", G), "Autre", 10, Origine.PERSO, null);

        assertThat(RegroupementTickets.parCategorie(List.of(autre, fun, confiance, fun)))
                .extracting(LigneTickets::cle, LigneTickets::nbTickets)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Confiance", 1),
                        org.assertj.core.groups.Tuple.tuple("Fun", 2), org.assertj.core.groups.Tuple.tuple("Autre", 1));
    }

    @Test
    void origineEtRessentiDansLOrdreMetierAvecLesRessentisAbsentsEnDernier() {
        TicketStat skill = avec(simple(StatutTicket.GAGNE, "5", "5", G), "C", 1, Origine.SKILL, Ressenti.SANS_AVIS);
        TicketStat mixte = avec(simple(StatutTicket.GAGNE, "5", "5", G), "C", 1, Origine.MIXTE, null);
        TicketStat perso = avec(simple(StatutTicket.GAGNE, "5", "5", G), "C", 1, Origine.PERSO, Ressenti.SUIVI_ANALYSE);

        assertThat(RegroupementTickets.parOrigine(List.of(mixte, perso, skill))).extracting(LigneTickets::cle)
                .containsExactly("SKILL", "PERSO", "MIXTE");
        assertThat(RegroupementTickets.parRessenti(List.of(mixte, perso, skill))).extracting(LigneTickets::cle)
                .containsExactly("SUIVI_ANALYSE", "SANS_AVIS", "AUCUN");
    }

    // ---- par sélection ----

    @Test
    void lesAnnuleesSontExclues_duTauxEtUneSelectionEnAttenteNeCompteNulPart() {
        // Soldé par cash out : la deuxième sélection n'a jamais été réglée.
        TicketStat cashOut = ticket(J, StatutTicket.CASH_OUT, "10", "3", sel("Football", "Résultat", "1N2", G),
                sel("Football", "Buts", "Plus", W));
        TicketStat combine = ticket(J, StatutTicket.GAGNE, "5", "10", sel("Football", "Résultat", "1N2", G),
                sel("Football", "Résultat", "1N2", A));

        List<LigneSelections> familles = RegroupementSelections.regrouper(List.of(cashOut, combine), ClesSelection.FAMILLE);

        assertThat(familles).extracting(LigneSelections::cle).containsExactly("Résultat");
        LigneSelections resultat = familles.getFirst();
        assertThat(resultat.nbGagnees()).isEqualTo(2);
        assertThat(resultat.nbPerdues()).isZero();
        assertThat(resultat.nbAnnulees()).isEqualTo(1);
        assertThat(resultat.tauxReussite()).isEqualByComparingTo("1.0000");
        assertThat(resultat.simples().nbTickets()).as("aucun ticket simple").isZero();
    }

    @Test
    void ticketsSimplesSeulsPorteLeBilanDeLaDimension() {
        TicketStat simpleGagne = ticket(J, StatutTicket.GAGNE, "10", "8.50", sel("Tennis", "Jeux", "Total", G));
        TicketStat simplePerdu = ticket(J, StatutTicket.PERDU, "10", "-10", sel("tennis", "Jeux", "Total", P));
        TicketStat combine = ticket(J, StatutTicket.PERDU, "20", "-20", sel("Tennis", "Jeux", "Total", G),
                sel("Football", "Résultat", "1N2", P));

        List<LigneSelections> sports = RegroupementSelections.regrouper(List.of(simpleGagne, simplePerdu, combine),
                ClesSelection.SPORT);

        // « Tennis » et « tennis » ne font qu'un (casse ignorée), avec l'écriture rencontrée en premier.
        assertThat(sports).extracting(LigneSelections::cle).containsExactly("Tennis", "Football");
        LigneSelections tennis = sports.getFirst();
        assertThat(tennis.nbGagnees()).isEqualTo(2);
        assertThat(tennis.nbPerdues()).isEqualTo(1);
        assertThat(tennis.tauxReussite()).isEqualByComparingTo("0.6667");
        assertThat(tennis.simples().nbTickets()).isEqualTo(2);
        assertThat(tennis.simples().mises()).isEqualByComparingTo("20.00");
        assertThat(tennis.simples().gainNet()).as("le combiné n'est pas réparti").isEqualByComparingTo("-1.50");
        assertThat(tennis.simples().roi()).isEqualByComparingTo("-0.0750");
    }

    @Test
    void valeursAbsentesEtSelectionsPersoSontNommees() {
        TicketStat perso = ticket(J, StatutTicket.GAGNE, "5", "5", sel(null, " ", "m", G));
        TicketStat journal = ticket(J, StatutTicket.GAGNE, "5", "5", liee(null, G, null, "✅", "Skill v3"));

        assertThat(RegroupementSelections.regrouper(List.of(perso, journal), ClesSelection.SPORT))
                .extracting(LigneSelections::cle).containsExactly("Football", "Non renseigné");
        assertThat(RegroupementSelections.regrouper(List.of(perso, journal), ClesSelection.FAMILLE))
                .extracting(LigneSelections::cle).containsExactly("Non renseigné");
        assertThat(RegroupementSelections.regrouper(List.of(perso, journal), ClesSelection.VERSION_SKILL))
                .extracting(LigneSelections::cle).containsExactlyInAnyOrder("Perso", "Skill v3");
        assertThat(RegroupementSelections.regrouper(List.of(perso, journal), ClesSelection.STATUT_PROPOSITION))
                .extracting(LigneSelections::cle).containsExactlyInAnyOrder("Perso", "Non renseigné");
        assertThat(RegroupementSelections.regrouper(List.of(perso, journal), ClesSelection.NIVEAU_PARI))
                .extracting(LigneSelections::cle).containsExactlyInAnyOrder("Perso", "✅");
    }

    @Test
    void ticketSimpleSoldeParCashOutAvecSelectionEnAttenteReste_dansLesSimples() {
        TicketStat cashOut = ticket(J, StatutTicket.CASH_OUT, "10", "4", sel("Football", "Résultat", "1N2", W));

        List<LigneSelections> familles = RegroupementSelections.regrouper(List.of(cashOut), ClesSelection.FAMILLE);

        assertThat(familles).hasSize(1);
        assertThat(familles.getFirst().nbGagnees() + familles.getFirst().nbPerdues()).isZero();
        assertThat(familles.getFirst().tauxReussite()).isNull();
        assertThat(familles.getFirst().simples().gainNet()).isEqualByComparingTo("4.00");
    }

    // ---- fatales ----

    @Test
    void fataleSeuleSeulementDansUnCombinePerduEtSiUneSeuleSelectionEstPerdue() {
        TicketStat uneFatale = ticket(J, StatutTicket.PERDU, "5", "-5", sel("Football", "Résultat", "1N2", G),
                sel("Football", "Buteur", "Buteur", P), sel("Football", "Résultat", "1N2", A));
        TicketStat deuxPerdues = ticket(J, StatutTicket.PERDU, "5", "-5", sel("Football", "Buteur", "Buteur", P),
                sel("Football", "Buteur", "Buteur", P));
        TicketStat simplePerdu = simple(StatutTicket.PERDU, "5", "-5", P);
        TicketStat combineGagne = ticket(J, StatutTicket.GAGNE, "5", "9", sel("Football", "Buteur", "Buteur", G),
                sel("Football", "Résultat", "1N2", G));

        Fatales f = Fatales.calculer(List.of(uneFatale, deuxPerdues, simplePerdu, combineGagne));

        assertThat(f.nbCombinesPerdus()).as("le simple perdu n'est pas un combiné").isEqualTo(2);
        // Buteur (sans remplaçant) : P (fatale), P, P, G = 4 sélections jouées, 1 fatale ; Résultat : G, G = 2 (l'annulée est exclue).
        assertThat(f.parFamille()).extracting(LigneFatales::cle, LigneFatales::nbFatales, LigneFatales::nbEnCombine)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Buteur · sans remplaçant", 1, 4),
                        org.assertj.core.groups.Tuple.tuple("Résultat", 0, 2));
        assertThat(f.parFamille().getFirst().taux()).isEqualByComparingTo("0.2500");
        assertThat(f.parFamille().get(1).taux()).isEqualByComparingTo("0.0000");
    }

    @Test
    void aucunCombineDonneDesListesVides() {
        Fatales f = Fatales.calculer(List.of(simple(StatutTicket.PERDU, "5", "-5", P)));

        assertThat(f.nbCombinesPerdus()).isZero();
        assertThat(f.parFamille()).isEmpty();
        assertThat(f.parMarche()).isEmpty();
        assertThat(f.parStatutProposition()).isEmpty();
    }

    // ---- ventilation Buteur / Décisif par remplaçant (lot 10) ----

    @Test
    void butDecisifVentilesParRemplacantEtLesAutresFamillesInchangees() {
        TicketStat sansRemplacant = simpleAvec(StatutTicket.GAGNE, "5", "3", joueur("Buteur", false, G));
        TicketStat avecRemplacant = simpleAvec(StatutTicket.PERDU, "5", "-5", joueur("Buteur", true, P));
        TicketStat avecRemplacantGagne = simpleAvec(StatutTicket.GAGNE, "5", "3", joueur("Buteur", true, G));
        TicketStat decisif = simpleAvec(StatutTicket.PERDU, "5", "-5", joueur("Décisif", true, P));
        TicketStat decisifSansAccent = simpleAvec(StatutTicket.GAGNE, "5", "4", joueur("decisif", false, G));
        TicketStat resultat = simple(StatutTicket.GAGNE, "5", "2", G);

        List<LigneSelections> familles = RegroupementSelections.regrouper(
                List.of(sansRemplacant, avecRemplacant, avecRemplacantGagne, decisif, decisifSansAccent, resultat),
                ClesSelection.FAMILLE);

        assertThat(familles).extracting(LigneSelections::cle, LigneSelections::nbGagnees, LigneSelections::nbPerdues)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Buteur · sans remplaçant", 1, 0),
                        org.assertj.core.groups.Tuple.tuple("Buteur · avec remplaçant", 1, 1),
                        org.assertj.core.groups.Tuple.tuple("Décisif · avec remplaçant", 0, 1),
                        org.assertj.core.groups.Tuple.tuple("decisif · sans remplaçant", 1, 0),
                        org.assertj.core.groups.Tuple.tuple("Résultat", 1, 0));
        LigneSelections avec = familles.stream().filter(l -> l.cle().equals("Buteur · avec remplaçant")).findFirst()
                .orElseThrow();
        assertThat(avec.simples().gainNet()).as("bilan des simples de la variante").isEqualByComparingTo("-2.00");
    }

    @Test
    void lesFatalesSontAussiVentileesParRemplacant() {
        TicketStat fataleAvecRemplacant = ticket(J, StatutTicket.PERDU, "5", "-5", sel("Football", "Résultat", "1N2", G),
                joueur("Buteur", true, P));

        Fatales f = Fatales.calculer(List.of(fataleAvecRemplacant));

        assertThat(f.parFamille()).extracting(LigneFatales::cle, LigneFatales::nbFatales)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Buteur · avec remplaçant", 1),
                        org.assertj.core.groups.Tuple.tuple("Résultat", 0));
    }

    private static TicketStat simpleAvec(StatutTicket statut, String mise, String gain, SelectionStat selection) {
        return ticket(J, statut, mise, gain, selection);
    }
}
