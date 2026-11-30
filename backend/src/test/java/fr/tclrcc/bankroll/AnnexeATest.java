package fr.tclrcc.bankroll;

import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.ANNULE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.EN_ATTENTE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.GAGNE;
import static fr.tclrcc.bankroll.ticket.domaine.ResultatSelection.PERDU;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.bankroll.domaine.CadreDeMise;
import fr.tclrcc.bankroll.bankroll.domaine.CalculBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.Decision;
import fr.tclrcc.bankroll.bankroll.domaine.Depassement;
import fr.tclrcc.bankroll.bankroll.domaine.EtatBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.LimitesMise;
import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.NouvelleMise;
import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TypeDepassement;
import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import fr.tclrcc.bankroll.commun.domaine.Fuseau;
import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;
import fr.tclrcc.bankroll.parametres.domaine.ModeUnite;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.domaine.CleStable;
import fr.tclrcc.bankroll.proposition.domaine.IdentitePari;
import fr.tclrcc.bankroll.proposition.domaine.LigneJournal;
import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;
import fr.tclrcc.bankroll.proposition.domaine.ParseurLigneJournal;
import fr.tclrcc.bankroll.proposition.domaine.ReportResultat;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import fr.tclrcc.bankroll.proposition.domaine.ValeursCellule;
import fr.tclrcc.bankroll.ticket.CategorieTicket;
import fr.tclrcc.bankroll.ticket.Selection;
import fr.tclrcc.bankroll.ticket.Ticket;
import fr.tclrcc.bankroll.ticket.domaine.CalculCote;
import fr.tclrcc.bankroll.ticket.domaine.CalculGainNet;
import fr.tclrcc.bankroll.ticket.domaine.CoteResultat;
import fr.tclrcc.bankroll.ticket.domaine.ReglementTicket;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import fr.tclrcc.bankroll.ticket.domaine.SelectionsFatales;
import fr.tclrcc.bankroll.ticket.domaine.StatutDerive;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * SPEC.md, annexe A : un test par cas obligatoire. Java pur, sans Spring. Les cas 23 à 28 (lecture d'une capture, qui
 * demande Tesseract pour les deux premiers) sont dans le paquet {@code capture}, avec leur numéro dans le nom du test :
 * {@code LectureFixturesTest}, {@code ParseurTicketBetclicTest}, {@code RapprochementJournalTest} et
 * {@code ControlesCaptureTest}.
 */
class AnnexeATest {

    private static final LocalDate SOIREE = LocalDate.of(2026, 11, 27);

    @Test
    @DisplayName("Cas 1 — Simple gagné 10 € @ 1,85 → +8,50 €")
    void cas01_simpleGagne10EurosA185DonnePlus850() {
        assertThat(gainNet(StatutTicket.GAGNE, "10", false, "1.85")).isEqualTo(eur("8.50"));
    }

    @Test
    @DisplayName("Cas 2 — Simple perdu 10 € → −10,00 €")
    void cas02_simplePerdu10EurosDonneMoins1000() {
        assertThat(gainNet(StatutTicket.PERDU, "10", false, "1.85")).isEqualTo(eur("-10.00"));
    }

    @Test
    @DisplayName("Cas 3 — Combiné 3 sélections gagné 5 € @ 4,62 → +18,10 €")
    void cas03_combine3SelectionsGagne5EurosA462DonnePlus1810() {
        StatutTicket statut = StatutDerive.deriver(StatutTicket.EN_COURS, List.of(GAGNE, GAGNE, GAGNE));

        assertThat(statut).isEqualTo(StatutTicket.GAGNE);
        assertThat(gainNet(statut, "5", false, "4.62")).isEqualTo(eur("18.10"));
    }

    @Test
    @DisplayName("Cas 4 — Combiné 3 sélections, 1 perdue → statut PERDU, −5,00 €, sélection perdue « fatale seule »")
    void cas04_combine3Selections1PerdueDonnePerduMoins500EtFataleSeule() {
        List<ResultatSelection> resultats = List.of(GAGNE, PERDU, GAGNE);

        StatutTicket statut = StatutDerive.deriver(StatutTicket.EN_COURS, resultats);

        assertThat(statut).isEqualTo(StatutTicket.PERDU);
        assertThat(gainNet(statut, "5", false, "4.62")).isEqualTo(eur("-5.00"));
        List<String> selections = List.of("A", "B", "C");
        assertThat(SelectionsFatales.fataleSeule(statut, selections, s -> resultats.get(selections.indexOf(s))))
                .contains("B");
    }

    @Test
    @DisplayName("Cas 5 — Combiné 3 sélections, 2 perdues → aucune « fatale seule »")
    void cas05_combine3Selections2PerduesAucuneFataleSeule() {
        List<ResultatSelection> resultats = List.of(PERDU, GAGNE, PERDU);
        StatutTicket statut = StatutDerive.deriver(StatutTicket.EN_COURS, resultats);

        assertThat(statut).isEqualTo(StatutTicket.PERDU);
        assertThat(SelectionsFatales.fataleSeule(statut, resultats, r -> r)).isEmpty();
    }

    @Test
    @DisplayName("Cas 6 — Combiné 3 sélections dont 1 annulée, 2 gagnées → GAGNE, cote estimée = coteFinale / cote annulée")
    void cas06_combine1Annulee2GagneesDonneGagneEtCoteEstimee() {
        List<CoteResultat> selections = List.of(
                new CoteResultat(new BigDecimal("1.50"), GAGNE),
                new CoteResultat(new BigDecimal("1.40"), GAGNE),
                new CoteResultat(new BigDecimal("2.20"), ANNULE));

        StatutTicket statut = StatutDerive.deriver(StatutTicket.EN_COURS,
                selections.stream().map(CoteResultat::resultat).toList());

        assertThat(statut).isEqualTo(StatutTicket.GAGNE);
        // 4,62 / 2,20 = 2,10
        assertThat(CalculCote.estimeeApresAnnulation(new BigDecimal("4.62"), selections))
                .contains(new BigDecimal("2.10"));
    }

    @Test
    @DisplayName("Cas 7 — Toutes annulées → REMBOURSE, 0 €")
    void cas07_toutesAnnuleesDonneRembourseZero() {
        StatutTicket statut = StatutDerive.deriver(StatutTicket.EN_COURS, List.of(ANNULE, ANNULE, ANNULE));

        assertThat(statut).isEqualTo(StatutTicket.REMBOURSE);
        assertThat(gainNet(statut, "5", false, "4.62")).isEqualTo(eur("0.00"));
    }

    @Test
    @DisplayName("Cas 8 — Freebet 10 € @ 2,00 gagné → +10,00 €, aucune sortie de bankroll")
    void cas08_freebet10EurosA200GagneDonnePlus1000SansSortieDeBankroll() {
        assertThat(gainNet(StatutTicket.GAGNE, "10", true, "2.00")).isEqualTo(eur("10.00"));

        BigDecimal capital = eur("100.00");
        List<MouvementBankroll> mouvements = List.of(
                new MouvementBankroll(SOIREE, TypeMouvement.FREEBET_RECU, eur("10.00")));
        EtatBankroll pendant = CalculBankroll.etat(capital, mouvements,
                List.of(new TicketBankroll(SOIREE, StatutTicket.EN_COURS, eur("10.00"), true, null)));
        assertThat(pendant.courante()).isEqualTo(eur("100.00"));
        assertThat(pendant.misesEngagees()).isEqualTo(eur("0.00"));
        assertThat(pendant.disponible()).isEqualTo(eur("100.00"));
        assertThat(pendant.soldeFreebet()).isEqualTo(eur("0.00"));

        EtatBankroll apres = CalculBankroll.etat(capital, mouvements,
                List.of(new TicketBankroll(SOIREE, StatutTicket.GAGNE, eur("10.00"), true, eur("10.00"))));
        assertThat(apres.courante()).isEqualTo(eur("110.00"));
    }

    @Test
    @DisplayName("Cas 9 — Freebet perdu → 0 €")
    void cas09_freebetPerduDonneZero() {
        assertThat(gainNet(StatutTicket.PERDU, "10", true, "2.00")).isEqualTo(eur("0.00"));
    }

    @Test
    @DisplayName("Cas 10 — Cash out 20 € sur mise 10 € → +10,00 €")
    void cas10_cashOut20EurosSurMise10DonnePlus1000() {
        ReglementTicket ticket = new ReglementTicket(StatutTicket.CASH_OUT, eur("10"), false, new BigDecimal("3.50"),
                eur("20"), null);

        assertThat(CalculGainNet.calculer(ticket)).contains(eur("10.00"));
    }

    @Test
    @DisplayName("Cas 11 — gainCredite 47,30 € sur mise 10 € → +37,30 € (prime sur le calcul)")
    void cas11_gainCredite4730SurMise10DonnePlus3730() {
        // Le calcul donnerait 10 × 4,50 − 10 = +35,00 € ; le montant crédité par Betclic prime.
        ReglementTicket ticket = new ReglementTicket(StatutTicket.GAGNE, eur("10"), false, new BigDecimal("4.50"),
                null, eur("47.30"));

        assertThat(CalculGainNet.calculer(ticket)).contains(eur("37.30"));
    }

    @Test
    @DisplayName("Cas 12 — Pari posé le 28/11 à 00:40 → journée de jeu du 27/11")
    void cas12_pariPose28Novembre0040DonneJourneeDu27() {
        var pose = LocalDateTime.of(2026, 11, 28, 0, 40).atZone(Fuseau.PARIS).toInstant();

        assertThat(JourneeDeJeu.de(pose)).isEqualTo(LocalDate.of(2026, 11, 27));
    }

    @Test
    @DisplayName("Cas 13 — Plafond soirée 30 €, déjà 25 € misés, nouvelle mise 10 € → dépassement, refus sans case cochée + motif")
    void cas13_plafond30Deja25Nouvelle10DonneDepassementEtRefusSansCaseEtMotif() {
        LimitesMise limites = new LimitesMise(eur("30"), null, null, null);
        List<TicketBankroll> deja = List.of(
                new TicketBankroll(SOIREE, StatutTicket.EN_COURS, eur("15"), false, null),
                new TicketBankroll(SOIREE, StatutTicket.PERDU, eur("10"), false, eur("-10")));

        List<Depassement> depassements = CadreDeMise.verifierTicket(limites, null,
                new NouvelleMise(SOIREE, eur("10"), false), deja);

        assertThat(depassements).containsExactly(
                new Depassement(TypeDepassement.PLAFOND_SOIREE, eur("30"), eur("35.00")));
        assertThat(CadreDeMise.decider(depassements, false, null)).isInstanceOf(Decision.Refusee.class);
        assertThat(CadreDeMise.decider(depassements, false, "Soirée LDC")).isInstanceOf(Decision.Refusee.class);
        assertThat(CadreDeMise.decider(depassements, true, "  ")).isInstanceOf(Decision.Refusee.class);
        assertThat(CadreDeMise.decider(depassements, true, "Soirée LDC"))
                .isEqualTo(new Decision.Autorisee(true, "Soirée LDC", List.of()));
    }

    @Test
    @DisplayName("Cas 14 — Freebet ignoré dans le plafond soirée")
    void cas14_freebetIgnoreDansLePlafondSoiree() {
        LimitesMise limites = new LimitesMise(eur("30"), null, null, null);
        List<TicketBankroll> deja = List.of(
                new TicketBankroll(SOIREE, StatutTicket.EN_COURS, eur("15"), false, null),
                new TicketBankroll(SOIREE, StatutTicket.EN_COURS, eur("10"), true, null));

        // 15 € réels + 10 € freebet déjà joués : seule la mise réelle compte, 15 + 10 = 25 ≤ 30.
        assertThat(CadreDeMise.verifierTicket(limites, null, new NouvelleMise(SOIREE, eur("10"), false), deja))
                .isEmpty();
        // Nouvelle mise en freebet : jamais soumise au plafond.
        assertThat(CadreDeMise.verifierTicket(limites, null, new NouvelleMise(SOIREE, eur("20"), true), deja))
                .isEmpty();
    }

    @Test
    @DisplayName("Cas 15 — Statut CASH_OUT manuel non écrasé par une mise à jour de sélection")
    void cas15_statutCashOutManuelNonEcraseParUneMiseAJourDeSelection() {
        assertThat(StatutDerive.deriver(StatutTicket.CASH_OUT, List.of(GAGNE, PERDU, EN_ATTENTE)))
                .isEqualTo(StatutTicket.CASH_OUT);
        assertThat(StatutDerive.deriver(StatutTicket.CASH_OUT, List.of(GAGNE, GAGNE, GAGNE)))
                .isEqualTo(StatutTicket.CASH_OUT);
    }

    @Test
    @DisplayName("Cas 16 — Correction manuelle d'un résultat non écrasée par l'import suivant")
    void cas16_correctionManuelleNonEcraseeParLImportSuivant() {
        // 1er import : le journal dit G, la sélection EN_ATTENTE passe à GAGNE (resultatImporte = true).
        assertThat(ReportResultat.aAppliquer(EN_ATTENTE, false, ResultatProposition.GAGNE)).contains(GAGNE);
        // Tony corrige à la main en PERDU : resultatImporte = false. L'import suivant (toujours G) ne touche à rien.
        assertThat(ReportResultat.aAppliquer(PERDU, false, ResultatProposition.GAGNE)).isEmpty();
        // Même si le journal change ensuite.
        assertThat(ReportResultat.aAppliquer(PERDU, false, ResultatProposition.REMBOURSE)).isEmpty();
    }

    @Test
    @DisplayName("Cas 17 — Clé stable identique après tri du Sheets ; doublon exact → suffixe d'occurrence")
    void cas17_cleStableIdentiqueApresTriEtSuffixePourDoublon() {
        IdentitePari gojo = new IdentitePari(LocalDate.of(2026, 11, 11), "Tennis", "Gojo - Humbert",
                "Gagne au moins 1 set", "Gojo", "Skill v1");
        IdentitePari psg = new IdentitePari(LocalDate.of(2026, 11, 12), "Foot", "PSG - OM", "Plus de 2,5 buts",
                "Oui", "Skill v2");
        IdentitePari psgDoublon = new IdentitePari(LocalDate.of(2026, 11, 12), "Foot", "PSG - OM",
                "Plus de 2,5 buts", "Oui", "Skill v2");

        List<String> avant = CleStable.attribuer(List.of(gojo, psg, psgDoublon));
        List<String> apresTri = CleStable.attribuer(List.of(psg, gojo, psgDoublon));

        String basePsg = CleStable.base(psg);
        assertThat(avant).containsExactly(CleStable.base(gojo), basePsg, basePsg + "-2");
        assertThat(apresTri).containsExactlyInAnyOrderElementsOf(avant);
        assertThat(apresTri.get(1)).isEqualTo(avant.get(0));
        assertThat(basePsg).hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    @DisplayName("Cas 18 — Parseur : \"1,50\", 1.5, \"67,0%\", cellule vide, ligne sans match")
    void cas18_parseurValeursToleranteEtLigneSansMatch() {
        assertThat(ValeursCellule.nombre("1,50")).contains(new BigDecimal("1.50"));
        assertThat(ValeursCellule.nombre(1.5)).contains(new BigDecimal("1.5"));
        assertThat(ValeursCellule.pourcentage("67,0%")).contains(new BigDecimal("0.670"));
        assertThat(ValeursCellule.nombre("")).isEmpty();
        assertThat(ValeursCellule.nombre(null)).isEmpty();
        assertThat(ValeursCellule.texte("")).isNull();

        List<Object> sansMatch = new ArrayList<>(Arrays.asList("11/11/2026", "Tennis", "ATP Stockholm", "",
                "Gagne au moins 1 set", "Gojo", "1,54"));
        assertThat(ParseurLigneJournal.parser(sansMatch, 7))
                .isEqualTo(new LigneJournal.Ignoree(7, "match absent"));
    }

    @Test
    @DisplayName("Cas 19 — Unité POURCENTAGE 2 % d'une bankroll de 263 € → 5,26 € arrondi à 5,50 €")
    void cas19_unitePourcentage2PourcentDe263DonneArrondiA550() {
        assertThat(CalculBankroll.unite(ModeUnite.POURCENTAGE, new BigDecimal("2"), eur("263")))
                .isEqualTo(eur("5.50"));
    }

    @Test
    @DisplayName("Cas 20 — Freebet 10 € sur ticket REMBOURSE → solde freebet inchangé")
    void cas20_freebet10EurosSurTicketRembourseSoldeFreebetInchange() {
        List<MouvementBankroll> mouvements = List.of(
                new MouvementBankroll(SOIREE, TypeMouvement.FREEBET_RECU, eur("10")));
        BigDecimal avant = CalculBankroll.soldeFreebet(mouvements, List.of());

        BigDecimal apres = CalculBankroll.soldeFreebet(mouvements,
                List.of(new TicketBankroll(SOIREE, StatutTicket.REMBOURSE, eur("10"), true, eur("0"))));

        assertThat(avant).isEqualTo(eur("10.00"));
        assertThat(apres).isEqualTo(avant);
    }

    @Test
    @DisplayName("Cas 21 — Unité 5,10 € → 5,00 €")
    void cas21_unite510ArrondieA500() {
        assertThat(CalculBankroll.arrondiDemiEuro(new BigDecimal("5.10"))).isEqualTo(eur("5.00"));
        // Même chose via le calcul complet : 2 % de 255 € = 5,10 €.
        assertThat(CalculBankroll.unite(ModeUnite.POURCENTAGE, new BigDecimal("2"), eur("255")))
                .isEqualTo(eur("5.00"));
    }

    @Test
    @DisplayName("Cas 22 — Cote proposée 1,83, cote prise 1,72, simple 0,50 € gagné → +0,36 €, sélection enregistrée à 1,72")
    void cas22_coteReellementPriseDeLaSelectionEtGainDuSimple() {
        Proposition krstovic = new Proposition("cle-krstovic", new PropositionLue(LocalDate.of(2026, 11, 30), "Football",
                "Serie A", "Lecce - Atalanta", "Buteur", "Nikola Krstovic", new BigDecimal("1.83"),
                ResultatProposition.EN_ATTENTE, null, null, null, "Joueur", "⚠️", "Skill v3", "Buteur", 4),
                java.time.Instant.parse("2026-11-30T10:00:00Z"));

        Selection selection = Selection.depuisProposition(krstovic, new BigDecimal("1.72"));
        Ticket ticket = new Ticket(java.time.Instant.parse("2026-11-30T17:00:00Z"), new CategorieTicket("Fun", 3),
                new BigDecimal("0.50"), false, new BigDecimal("1.72"));
        ticket.ajouterSelection(selection);
        selection.definirRemplacant(true);
        selection.modifierResultatManuellement(GAGNE);
        ticket.recalculer();

        assertThat(selection.getCoteProposee()).isEqualByComparingTo("1.83");
        assertThat(selection.getCote()).isEqualByComparingTo("1.72");
        assertThat(selection.isRemplacant()).isTrue();
        assertThat(selection.getChoix()).isEqualTo("Nikola Krstovic (ou son remplaçant)");
        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.GAGNE);
        assertThat(ticket.getGainNet()).isEqualTo(eur("0.36"));
        assertThat(gainNet(StatutTicket.GAGNE, "0.50", false, "1.72")).isEqualTo(eur("0.36"));
    }

    private static BigDecimal gainNet(StatutTicket statut, String mise, boolean freebet, String cote) {
        return CalculGainNet.calculer(new ReglementTicket(statut, new BigDecimal(mise), freebet, new BigDecimal(cote),
                null, null)).orElseThrow();
    }

    private static BigDecimal eur(String montant) {
        return new BigDecimal(montant).setScale(2);
    }
}
