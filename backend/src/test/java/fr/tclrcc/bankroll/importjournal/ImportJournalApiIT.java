package fr.tclrcc.bankroll.importjournal;

import static fr.tclrcc.bankroll.importjournal.FixturesJournal.GOJO;
import static fr.tclrcc.bankroll.importjournal.FixturesJournal.principal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import fr.tclrcc.bankroll.AbstractApiIT;
import fr.tclrcc.bankroll.commun.api.ServiceExterneException;

class ImportJournalApiIT extends AbstractApiIT {

    private static final String SOIREE = "2026-11-12T19:00:00Z";

    @Autowired
    private JdbcTemplate jdbc;

    private final List<List<Object>> journal = new ArrayList<>();

    @BeforeEach
    void journalConfigure() {
        journal.clear();
        when(sheets.configurationManquante()).thenReturn(Optional.empty());
        when(sheets.lirePlage()).thenAnswer(i -> new ArrayList<>(journal));
    }

    private static List<Object> psgOm(String resultat) {
        return principal("12/11/2026", "PSG - OM", "PSG", 1.9, resultat);
    }

    private static List<Object> lyonNice(String resultat) {
        return principal("12/11/2026", "Lyon - Nice", "Oui", "1,75", resultat);
    }

    private Rep importer() {
        return post("/import/journal", "");
    }

    private long idProposition(String match) {
        return jdbc.queryForObject("SELECT id FROM proposition WHERE nom_match = ?", Long.class, match);
    }

    private Timestamp importeLe(String match) {
        return jdbc.queryForObject("SELECT importe_le FROM proposition WHERE nom_match = ?", Timestamp.class, match);
    }

    private boolean vue(String match) {
        return jdbc.queryForObject("SELECT vue_au_dernier_import FROM proposition WHERE nom_match = ?",
                Boolean.class, match);
    }

    // ---- rapport ----

    @Test
    void aucunImportEncoreDerniersRapportVide() {
        get("/import/dernier").attendu(204);
    }

    @Test
    void premierImportCreeLesPropositionsEtProduitLeRapport() {
        journal.addAll(List.of(
                GOJO,
                psgOm(""),
                lyonNice(""),
                List.of(),
                Arrays.asList("12/11/2026", "Foot", "L1", ""),
                Arrays.asList("", "Foot", "L1", "Nantes - Metz"),
                Arrays.asList("", "Foot", "L1", "Rennes - Lens")));

        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.lues")).isEqualTo(7);
        assertThat(r.<Integer>lire("$.creees")).isEqualTo(3);
        assertThat(r.<Integer>lire("$.misesAJour")).isZero();
        assertThat(r.<Integer>lire("$.inchangees")).isZero();
        assertThat(r.<Integer>lire("$.ignorees")).isEqualTo(4);
        assertThat(r.<Boolean>lire("$.succes")).isTrue();
        assertThat(r.texte("$.declencheur")).isEqualTo("MANUEL");
        assertThat(r.texte("$.date")).isNotBlank();
        assertThat(r.<List<String>>lire("$.raisons[*].raison")).containsExactly("ligne vide", "match absent",
                "date absente");
        assertThat(r.<List<Integer>>lire("$.raisons[2].lignes")).containsExactly(7, 8);
        assertThat(r.<Integer>lire("$.raisons[2].nombre")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM proposition", Integer.class)).isEqualTo(3);

        Rep dernier = get("/import/dernier").attendu(200);
        assertThat(dernier.<Integer>lire("$.id")).isEqualTo(r.<Integer>lire("$.id"));
        assertThat(dernier.<Integer>lire("$.creees")).isEqualTo(3);
        assertThat(dernier.<List<Integer>>lire("$.raisons[0].lignes")).containsExactly(5);

        Rep propositions = get("/propositions?journee=2026-11-12").attendu(200);
        // journée de jeu ± 1 jour : le 11/11 (Gojo) en fait partie
        assertThat(propositions.<List<String>>lire("$[*].match")).containsExactly("Gojo - Humbert", "PSG - OM",
                "Lyon - Nice");
        assertThat(propositions.texte("$[1].propositions[0].statutProposition")).isEqualTo("Principal");
    }

    @Test
    void ligneReelleDuJournalEstImporteeAvecSesChamps() {
        journal.add(GOJO);

        importer().attendu(200);

        assertThat(jdbc.queryForMap("""
                SELECT sport, competition, marche, choix, cote, resultat, commentaire, surface, niveau_competition,
                       statut_proposition, niveau_pari, version_skill, famille, ligne_source, date_pari::text AS jour
                FROM proposition WHERE nom_match = 'Gojo - Humbert'"""))
                .containsEntry("sport", "Tennis")
                .containsEntry("competition", "ATP Stockholm")
                .containsEntry("marche", "Gagne au moins 1 set")
                .containsEntry("choix", "Gojo")
                .containsEntry("resultat", "PERDU")
                .containsEntry("commentaire", "8e de finale...")
                .containsEntry("surface", "Dur indoor")
                .containsEntry("niveau_competition", "ATP 250")
                .containsEntry("statut_proposition", null)
                .containsEntry("niveau_pari", null)
                .containsEntry("version_skill", "Skill v1")
                .containsEntry("famille", "Vainqueur et sets")
                .containsEntry("ligne_source", 2)
                .containsEntry("jour", "2026-11-11");
    }

    // ---- upsert ----

    @Test
    void reimportIdentiqueNeToucheRien() {
        journal.addAll(List.of(psgOm(""), lyonNice("")));
        importer().attendu(200);
        Timestamp avant = importeLe("PSG - OM");

        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.lues")).isEqualTo(2);
        assertThat(r.<Integer>lire("$.creees")).isZero();
        assertThat(r.<Integer>lire("$.misesAJour")).isZero();
        assertThat(r.<Integer>lire("$.inchangees")).isEqualTo(2);
        assertThat(importeLe("PSG - OM")).isEqualTo(avant);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM proposition", Integer.class)).isEqualTo(2);
    }

    @Test
    void trierOuInsererDansLeSheetsNeChangeNiLesClesNiLesCompteurs() {
        journal.addAll(List.of(psgOm(""), lyonNice("")));
        importer().attendu(200);
        long id = idProposition("PSG - OM");
        assertThat(jdbc.queryForObject("SELECT ligne_source FROM proposition WHERE id = ?", Integer.class, id))
                .isEqualTo(2);

        journal.clear();
        journal.addAll(List.of(GOJO, lyonNice(""), psgOm("")));
        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.creees")).isEqualTo(1);
        assertThat(r.<Integer>lire("$.misesAJour")).isZero();
        assertThat(r.<Integer>lire("$.inchangees")).isEqualTo(2);
        assertThat(idProposition("PSG - OM")).isEqualTo(id);
        assertThat(jdbc.queryForObject("SELECT ligne_source FROM proposition WHERE id = ?", Integer.class, id))
                .as("numéro de ligne informatif mis à jour").isEqualTo(4);
    }

    @Test
    void doublonExactGardeDeuxPropositionsDistinctes() {
        journal.addAll(List.of(psgOm(""), psgOm("")));

        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.creees")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT cle_stable) FROM proposition", Integer.class))
                .isEqualTo(2);
        assertThat(importer().attendu(200).<Integer>lire("$.inchangees")).isEqualTo(2);
    }

    @Test
    void uneLigneModifieeDansLeJournalEstMiseAJour() {
        journal.addAll(List.of(psgOm(""), lyonNice("")));
        importer().attendu(200);
        journal.set(0, principal("12/11/2026", "PSG - OM", "PSG", 2.05, ""));

        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.misesAJour")).isEqualTo(1);
        assertThat(r.<Integer>lire("$.inchangees")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT cote FROM proposition WHERE nom_match = 'PSG - OM'",
                java.math.BigDecimal.class)).isEqualByComparingTo("2.05");
    }

    @Test
    void propositionAbsenteNEstJamaisSupprimeeEtReapparait() {
        journal.addAll(List.of(psgOm(""), lyonNice("")));
        importer().attendu(200);
        journal.remove(1);

        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.devenuesAbsentes")).isEqualTo(1);
        assertThat(vue("Lyon - Nice")).isFalse();
        assertThat(vue("PSG - OM")).isTrue();
        assertThat(get("/propositions?journee=2026-11-12").<List<String>>lire("$[*].match"))
                .containsExactly("PSG - OM");
        // une absence déjà constatée n'est pas recomptée
        assertThat(importer().attendu(200).<Integer>lire("$.devenuesAbsentes")).isZero();

        journal.add(lyonNice(""));
        Rep retour = importer().attendu(200);

        assertThat(retour.<Integer>lire("$.misesAJour")).isEqualTo(1);
        assertThat(vue("Lyon - Nice")).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM proposition", Integer.class)).isEqualTo(2);
    }

    @Test
    void propositionLieeAUneSelectionResteEnBaseQuandElleQuitteLeJournal() {
        configurer();
        journal.add(psgOm(""));
        importer().attendu(200);
        long ticket = creerTicketLie(idProposition("PSG - OM"));
        journal.clear();
        journal.add(lyonNice(""));

        importer().attendu(200);

        assertThat(vue("PSG - OM")).isFalse();
        assertThat(get("/tickets/" + ticket).attendu(200).texte("$.selections[0].versionSkill")).isEqualTo("Skill v3");
    }

    // ---- report des résultats ----

    private long creerTicketLie(long... propositions) {
        StringBuilder selections = new StringBuilder();
        for (long p : propositions) {
            selections.append(selections.isEmpty() ? "" : ",").append("{\"propositionId\": ").append(p).append("}");
        }
        return post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 10, "selections": [%s]}
                """.formatted(SOIREE, idCategorie("Confiance"), selections)).attendu(201)
                .<Integer>lire("$.ticket.id");
    }

    @Test
    void leResultatDuJournalEstReporteSurLaSelectionLieeEnAttente() {
        configurer();
        journal.add(psgOm(""));
        importer().attendu(200);
        long ticket = creerTicketLie(idProposition("PSG - OM"));
        assertThat(get("/tickets/" + ticket).texte("$.statut")).isEqualTo("EN_COURS");

        journal.set(0, psgOm("G"));
        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.resultatsReportes")).isEqualTo(1);
        Rep t = get("/tickets/" + ticket).attendu(200);
        assertThat(t.texte("$.selections[0].resultat")).isEqualTo("GAGNE");
        assertThat(t.<Boolean>lire("$.selections[0].resultatImporte")).isTrue();
        assertThat(t.texte("$.statut")).isEqualTo("GAGNE");
        assertThat(t.montant("$.gainNet")).isEqualByComparingTo("9.00"); // 10 × (1,90 − 1)
    }

    @Test
    void leJournalPeutCorrigerSaPropreErreurMaisPasLaMainDeTony() {
        configurer();
        journal.add(psgOm(""));
        importer().attendu(200);
        long ticket = creerTicketLie(idProposition("PSG - OM"));
        int selection = get("/tickets/" + ticket).<Integer>lire("$.selections[0].id");

        journal.set(0, psgOm("G"));
        importer().attendu(200);
        // erreur de saisie corrigée dans le journal : G → P, la sélection suit (resultatImporte = true)
        journal.set(0, psgOm("P"));
        Rep correction = importer().attendu(200);
        assertThat(correction.<Integer>lire("$.resultatsReportes")).isEqualTo(1);
        Rep t = get("/tickets/" + ticket).attendu(200);
        assertThat(t.texte("$.selections[0].resultat")).isEqualTo("PERDU");
        assertThat(t.texte("$.statut")).isEqualTo("PERDU");
        assertThat(t.montant("$.gainNet")).isEqualByComparingTo("-10.00");

        // Tony corrige à la main : plus jamais écrasé (annexe A n° 16)
        put("/tickets/" + ticket + "/selections/" + selection + "/resultat", "{\"resultat\": \"GAGNE\"}").attendu(200);
        journal.set(0, psgOm("R"));
        Rep suivant = importer().attendu(200);

        assertThat(suivant.<Integer>lire("$.misesAJour")).as("la proposition, elle, est mise à jour").isEqualTo(1);
        assertThat(suivant.<Integer>lire("$.resultatsReportes")).isZero();
        Rep apres = get("/tickets/" + ticket).attendu(200);
        assertThat(apres.texte("$.selections[0].resultat")).isEqualTo("GAGNE");
        assertThat(apres.<Boolean>lire("$.selections[0].resultatImporte")).isFalse();
        assertThat(apres.texte("$.statut")).isEqualTo("GAGNE");
        assertThat(jdbc.queryForObject("SELECT resultat FROM proposition WHERE nom_match = 'PSG - OM'",
                String.class)).isEqualTo("REMBOURSE");
    }

    @Test
    void uneCelluleViderNeModifieRien() {
        configurer();
        journal.add(psgOm("G"));
        importer().attendu(200);
        long ticket = creerTicketLie(idProposition("PSG - OM")); // résultat repris dès la liaison (lot 3 bis)
        assertThat(get("/tickets/" + ticket).texte("$.selections[0].resultat")).isEqualTo("GAGNE");

        journal.set(0, psgOm(""));
        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.resultatsReportes")).isZero();
        assertThat(get("/tickets/" + ticket).texte("$.selections[0].resultat")).isEqualTo("GAGNE");
    }

    @Test
    void rembourseDevientAnnuleEtLeCombineSeRecalcule() {
        configurer();
        journal.addAll(List.of(psgOm(""), lyonNice("")));
        importer().attendu(200);
        long ticket = creerTicketLie(idProposition("PSG - OM"), idProposition("Lyon - Nice"));

        journal.set(0, psgOm("G"));
        importer().attendu(200);
        assertThat(get("/tickets/" + ticket).texte("$.statut")).as("une sélection encore en attente")
                .isEqualTo("EN_COURS");

        journal.set(1, lyonNice("R"));
        importer().attendu(200);

        Rep t = get("/tickets/" + ticket).attendu(200);
        assertThat(t.<List<String>>lire("$.selections[*].resultat")).containsExactly("GAGNE", "ANNULE");
        assertThat(t.texte("$.statut")).isEqualTo("GAGNE");
    }

    @Test
    void unCashOutPoseALaMainResteCashOutApresLeReport() {
        configurer();
        journal.add(psgOm(""));
        importer().attendu(200);
        long ticket = creerTicketLie(idProposition("PSG - OM"));
        post("/tickets/" + ticket + "/cash-out", "{\"montant\": 12}").attendu(200);

        journal.set(0, psgOm("P"));
        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.resultatsReportes")).isEqualTo(1);
        Rep t = get("/tickets/" + ticket).attendu(200);
        assertThat(t.texte("$.statut")).isEqualTo("CASH_OUT");
        assertThat(t.montant("$.gainNet")).isEqualByComparingTo("2.00");
    }

    @Test
    void selectionPersoOuPropositionSansTicketNeSontPasTouchees() {
        configurer();
        journal.add(psgOm(""));
        importer().attendu(200);
        long perso = post("/tickets", simple(SOIREE, idCategorie("Confiance"), "5", "2.00", "")).attendu(201)
                .<Integer>lire("$.ticket.id");

        journal.set(0, psgOm("G"));
        Rep r = importer().attendu(200);

        assertThat(r.<Integer>lire("$.resultatsReportes")).isZero();
        assertThat(get("/tickets/" + perso).texte("$.statut")).isEqualTo("EN_COURS");
    }

    // ---- erreurs ----

    @Test
    void journalNonConfigureDonne409SansRapport() {
        when(sheets.configurationManquante()).thenReturn(Optional.of("JOURNAL_SHEET_ID n'est pas renseigné."));

        Rep r = importer().problem(409);

        assertThat(r.texte("$.type")).isEqualTo("import-non-configure");
        assertThat(r.texte("$.detail")).contains("JOURNAL_SHEET_ID");
        get("/import/dernier").attendu(204);
    }

    @Test
    void echecDeGoogleDonne502EtLeRapportDEchecEstConserve() {
        journal.add(psgOm(""));
        importer().attendu(200);
        when(sheets.lirePlage()).thenThrow(new ServiceExterneException(
                "Google Sheets a répondu 403 : The caller does not have permission."));

        Rep r = importer().problem(502);

        assertThat(r.texte("$.detail")).contains("403");
        Rep dernier = get("/import/dernier").attendu(200);
        assertThat(dernier.<Boolean>lire("$.succes")).isFalse();
        assertThat(dernier.texte("$.erreur")).contains("The caller does not have permission");
        assertThat(dernier.<Integer>lire("$.lues")).isZero();
        assertThat(vue("PSG - OM")).as("rien n'a été modifié").isTrue();
    }

    @Test
    void journalVideNeMasquePasLesPropositionsExistantes() {
        journal.add(psgOm(""));
        importer().attendu(200);
        journal.clear();

        Rep r = importer().problem(502);

        assertThat(r.texte("$.detail")).contains("aucune ligne");
        assertThat(vue("PSG - OM")).isTrue();
        assertThat(get("/import/dernier").<Boolean>lire("$.succes")).isFalse();
    }

    @Test
    void unImportDejaEnCoursDonne409() throws Exception {
        journal.add(psgOm(""));
        CountDownLatch demarre = new CountDownLatch(1);
        CountDownLatch libere = new CountDownLatch(1);
        when(sheets.lirePlage()).thenAnswer(i -> {
            demarre.countDown();
            libere.await(10, TimeUnit.SECONDS);
            return new ArrayList<>(journal);
        });

        CompletableFuture<Rep> premier = CompletableFuture.supplyAsync(this::importer);
        assertThat(demarre.await(10, TimeUnit.SECONDS)).isTrue();
        Rep second = importer().problem(409);
        libere.countDown();

        assertThat(second.texte("$.type")).isEqualTo("import-en-cours");
        premier.get(10, TimeUnit.SECONDS).attendu(200);
    }

    @Test
    void seulsLesCentDerniersRapportsSontConserves() {
        journal.add(psgOm(""));
        for (int i = 0; i < ImportJournalService.RAPPORTS_CONSERVES + 3; i++) {
            importer().attendu(200);
        }

        assertThat(jdbc.queryForObject("SELECT count(*) FROM rapport_import", Integer.class))
                .isEqualTo(ImportJournalService.RAPPORTS_CONSERVES);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM rapport_import_ignoree", Integer.class)).isZero();
        assertThat(get("/import/dernier").<Integer>lire("$.id")).isEqualTo(ImportJournalService.RAPPORTS_CONSERVES + 3);
    }

    @Test
    void lesEndpointsExigentUneSession() {
        assertThat(client("10.1.2.3").get(BASE + "/import/dernier").statusCode()).isEqualTo(401);
    }
}
