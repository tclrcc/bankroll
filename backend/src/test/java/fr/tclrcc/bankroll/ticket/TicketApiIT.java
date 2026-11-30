package fr.tclrcc.bankroll.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;

class TicketApiIT extends AbstractApiIT {

    private static final String SOIREE = "2026-11-27T19:30:00Z";

    // ---- aides ----

    private long creer(String json) {
        return post("/tickets", json).attendu(201).<Integer>lire("$.ticket.id");
    }

    private long creerSimpleEnCours(String mise, String cote) {
        return creer(simple(SOIREE, idCategorie("Confiance"), mise, cote, ""));
    }

    /** Combiné perso de trois sélections (cotes 1,50 × 2,00 × 1,54 = 4,62). */
    private long creerCombine3(String mise) {
        return creer("""
                {"datePose": "%s", "categorieId": %d, "mise": %s, "coteFinale": 4.62,
                 "selections": [
                   {"sport": "Foot", "match": "A - B", "marche": "Résultat", "choix": "A", "cote": 1.50},
                   {"sport": "Foot", "match": "C - D", "marche": "Buts", "choix": "+2,5", "cote": 2.00},
                   {"sport": "Tennis", "match": "E - F", "marche": "Vainqueur", "choix": "E", "cote": 1.54}]}
                """.formatted(SOIREE, idCategorie("Confiance"), mise));
    }

    private Rep ticket(long id) {
        return get("/tickets/" + id).attendu(200);
    }

    private List<Integer> selections(long ticketId) {
        return ticket(ticketId).lire("$.selections[*].id");
    }

    private Rep regler(long ticketId, int selectionId, String resultat) {
        return put("/tickets/" + ticketId + "/selections/" + selectionId + "/resultat",
                "{\"resultat\": \"" + resultat + "\"}");
    }

    private void tout(long ticketId, String resultat) {
        for (int selection : selections(ticketId)) {
            regler(ticketId, selection, resultat).attendu(200);
        }
    }

    // ---- création ----

    @Test
    void creationRefuseeTantQueLesParametresNeSontPasConfigures() {
        Rep r = creerSimple(SOIREE, "10", "1.85").problem(409);

        assertThat(r.texte("$.type")).isEqualTo("parametres-non-configures");
        assertThat(get("/tickets").<Integer>lire("$.total")).isZero();
    }

    @Test
    void creeUnSimplePerso() {
        configurer();

        Rep r = creerSimple(SOIREE, "10", "1.85").attendu(201);

        assertThat(r.entete("Location")).endsWith("/bankroll/api/tickets/" + r.<Integer>lire("$.ticket.id"));
        assertThat(r.<List<Object>>lire("$.avertissements")).isEmpty();
        assertThat(r.texte("$.ticket.statut")).isEqualTo("EN_COURS");
        assertThat(r.texte("$.ticket.origine")).isEqualTo("PERSO");
        assertThat(r.texte("$.ticket.journeeJeu")).isEqualTo("2026-11-27");
        assertThat(r.texte("$.ticket.gainNet")).isNull();
        assertThat(r.<Integer>lire("$.ticket.nbSelections")).isEqualTo(1);
        assertThat(r.montant("$.ticket.mise")).isEqualByComparingTo("10.00");
        assertThat(r.montant("$.ticket.coteFinale")).isEqualByComparingTo("1.85");
        assertThat(r.texte("$.ticket.categorie.libelle")).isEqualTo("Confiance");
        assertThat(r.<Boolean>lire("$.ticket.depassementLimite")).isFalse();
        assertThat(r.<Integer>lire("$.ticket.selections[0].ordre")).isEqualTo(1);
        assertThat(r.texte("$.ticket.selections[0].resultat")).isEqualTo("EN_ATTENTE");
        assertThat(r.texte("$.ticket.selections[0].propositionId")).isNull();
    }

    @Test
    void unPariPoseApresMinuitCompteDansLaSoireeDeLaVeille() {
        configurer();

        Rep r = creerSimple("2026-11-27T23:40:00Z", "10", "1.85").attendu(201); // 28/11 00:40 à Paris

        assertThat(r.texte("$.ticket.journeeJeu")).isEqualTo("2026-11-27");
    }

    @Test
    void sansDatePoseLeTicketEstPoseMaintenant() {
        configurer();

        Rep r = creerSimple(null, "10", "1.85").attendu(201);

        assertThat(r.texte("$.ticket.datePose")).isNotBlank();
        assertThat(r.texte("$.ticket.journeeJeu")).isNotBlank();
    }

    @Test
    void combineMixteAvecSnapshotDesPropositionsEtCotePreRemplie() {
        configurer();
        long p1 = proposition("2026-11-27", "Foot", "PSG - OM", "Plus de 2,5 buts", "Oui", "1.81", 2);
        long p2 = proposition("2026-11-27", "Foot", "Lyon - Nice", "Résultat", "Lyon", "1.55", 3);

        Rep r = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 5, "ressenti": "SUIVI_ANALYSE", "note": "combiné du soir",
                 "selections": [
                   {"propositionId": %d},
                   {"propositionId": %d, "cote": 1.60},
                   {"sport": "Tennis", "match": "Sinner - Alcaraz", "marche": "Vainqueur", "choix": "Sinner", "cote": 1.70,
                    "famille": "Vainqueur et sets"}]}
                """.formatted(SOIREE, idCategorie("Fun"), p1, p2)).attendu(201);

        assertThat(r.texte("$.ticket.origine")).isEqualTo("MIXTE");
        assertThat(r.<Integer>lire("$.ticket.nbSelections")).isEqualTo(3);
        // 1,81 × 1,60 × 1,70 = 4,9232 → 4,92 : cote finale pré-remplie (SPEC §5.4)
        assertThat(r.montant("$.ticket.coteFinale")).isEqualByComparingTo("4.92");
        assertThat(r.texte("$.ticket.ressenti")).isEqualTo("SUIVI_ANALYSE");
        assertThat(r.texte("$.ticket.note")).isEqualTo("combiné du soir");
        assertThat(r.<Integer>lire("$.ticket.selections[0].propositionId")).isEqualTo((int) p1);
        assertThat(r.texte("$.ticket.selections[0].match")).isEqualTo("PSG - OM");
        assertThat(r.montant("$.ticket.selections[0].cote")).isEqualByComparingTo("1.81");
        assertThat(r.texte("$.ticket.selections[0].versionSkill")).isEqualTo("Skill v3");
        assertThat(r.texte("$.ticket.selections[0].statutProposition")).isEqualTo("Principal");
        assertThat(r.texte("$.ticket.selections[0].famille")).isEqualTo("Résultat");
        assertThat(r.montant("$.ticket.selections[1].cote")).as("cote saisie prime").isEqualByComparingTo("1.60");
        assertThat(r.texte("$.ticket.selections[2].propositionId")).isNull();
        assertThat(r.texte("$.ticket.selections[2].famille")).isEqualTo("Vainqueur et sets");
    }

    @Test
    void ticketEntierementLieAuJournalEstDOrigineSkill() {
        configurer();
        long p1 = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);

        Rep r = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 5, "selections": [{"propositionId": %d}]}
                """.formatted(SOIREE, idCategorie("Phare"), p1)).attendu(201);

        assertThat(r.texte("$.ticket.origine")).isEqualTo("SKILL");
        assertThat(r.montant("$.ticket.coteFinale")).isEqualByComparingTo("1.55");
    }

    @Test
    void validationDuCorpsEnProblemDetail() {
        configurer();
        long categorie = idCategorie("Confiance");

        Rep r = post("/tickets", "{\"mise\": 0, \"coteFinale\": 1.0, \"selections\": []}").problem(400);
        assertThat(r.texte("$.erreurs.categorieId")).isNotBlank();
        assertThat(r.texte("$.erreurs.mise")).isNotBlank();
        assertThat(r.texte("$.erreurs.coteFinale")).isNotBlank();
        assertThat(r.texte("$.erreurs.selections")).isNotBlank();

        post("/tickets", "{ pas du json").problem(400);
        post("/tickets", """
                {"categorieId": %d, "mise": 5, "ressenti": "BOF",
                 "selections": [{"match": "A - B", "marche": "M", "choix": "C", "cote": 2}]}
                """.formatted(categorie)).problem(400);
        post("/tickets", """
                {"categorieId": %d, "mise": 5,
                 "selections": [{"match": "A - B", "marche": "M", "choix": "C", "cote": 1.0}]}
                """.formatted(categorie)).problem(400);
        assertThat(get("/tickets").<Integer>lire("$.total")).isZero();
    }

    @Test
    void selectionPersoIncompleteEtReferencesInconnues() {
        configurer();
        long categorie = idCategorie("Confiance");

        Rep incomplete = post("/tickets", """
                {"categorieId": %d, "mise": 5, "selections": [{"sport": "Foot", "match": "A - B"}]}
                """.formatted(categorie)).problem(400);
        assertThat(incomplete.texte("$.detail")).contains("marche", "choix", "cote");

        post("/tickets", """
                {"categorieId": %d, "mise": 5, "selections": [{"propositionId": 99999}]}
                """.formatted(categorie)).problem(400);
        post("/tickets", simple(SOIREE, 99999, "5", "2.00", "")).problem(400);
    }

    @Test
    void categorieDesactiveeRefusee() {
        configurer();
        long fun = idCategorie("Fun");
        put("/categories/" + fun, "{\"libelle\": \"Fun\", \"active\": false}").attendu(200);

        Rep r = post("/tickets", simple(SOIREE, fun, "5", "2.00", "")).problem(409);

        assertThat(r.texte("$.type")).isEqualTo("categorie-inactive");
    }

    // ---- cadre de mise ----

    @Test
    void depassementDuPlafondSoireeRenvoie409AvecLaListe() {
        configurer("FIXE", "10.00", ", \"plafondSoiree\": 30");
        creerSimpleEnCours("25", "2.00");
        long categorie = idCategorie("Confiance");

        Rep r = post("/tickets", simple(SOIREE, categorie, "10", "2.00", "")).problem(409);

        assertThat(r.texte("$.type")).isEqualTo("depassement-limite");
        assertThat(r.<List<Object>>lire("$.depassements")).hasSize(1);
        assertThat(r.texte("$.depassements[0].type")).isEqualTo("PLAFOND_SOIREE");
        assertThat(r.<Boolean>lire("$.depassements[0].bloquant")).isTrue();
        assertThat(r.montant("$.depassements[0].seuil")).isEqualByComparingTo("30");
        assertThat(r.montant("$.depassements[0].valeur")).isEqualByComparingTo("35");
        assertThat(get("/tickets").<Integer>lire("$.total")).as("rien n'est enregistré").isEqualTo(1);
    }

    @Test
    void depassementAccepteExigeLaCaseEtUnMotif() {
        configurer("FIXE", "10.00", ", \"plafondSoiree\": 30");
        creerSimpleEnCours("25", "2.00");
        long categorie = idCategorie("Confiance");

        post("/tickets", simple(SOIREE, categorie, "10", "2.00", ", \"depassementAccepte\": true")).problem(409);
        post("/tickets", simple(SOIREE, categorie, "10", "2.00",
                ", \"depassementAccepte\": true, \"motifDepassement\": \"  \"")).problem(409);
        post("/tickets", simple(SOIREE, categorie, "10", "2.00", ", \"motifDepassement\": \"envie\"")).problem(409);

        Rep r = post("/tickets", simple(SOIREE, categorie, "10", "2.00",
                ", \"depassementAccepte\": true, \"motifDepassement\": \" derby à ne pas rater \"")).attendu(201);
        assertThat(r.<Boolean>lire("$.ticket.depassementLimite")).isTrue();
        assertThat(r.texte("$.ticket.motifDepassement")).isEqualTo("derby à ne pas rater");
        assertThat(get("/tickets/" + r.<Integer>lire("$.ticket.id")).texte("$.depassementLimite")).isEqualTo("true");
    }

    @Test
    void leFreebetNeCompteNiDansLePlafondNiDansLesLimites() {
        configurer("FIXE", "10.00", ", \"plafondSoiree\": 30");
        creerSimpleEnCours("25", "2.00");

        Rep r = post("/tickets", simple(SOIREE, idCategorie("Confiance"), "10", "2.00", ", \"freebet\": true"))
                .attendu(201);

        assertThat(r.<Boolean>lire("$.ticket.depassementLimite")).isFalse();
    }

    @Test
    void lePlafondSAppliqueParJourneeDeJeu() {
        configurer("FIXE", "10.00", ", \"plafondSoiree\": 30");
        creerSimpleEnCours("25", "2.00");

        creer(simple("2026-11-28T19:30:00Z", idCategorie("Confiance"), "25", "2.00", ""));
    }

    @Test
    void miseSuperieureACinqUnitesEstUnAvertissementNonBloquant() {
        configurer("FIXE", "5.00", "");

        Rep r = creerSimple(SOIREE, "30", "2.00").attendu(201);

        assertThat(r.<List<Object>>lire("$.avertissements")).hasSize(1);
        assertThat(r.texte("$.avertissements[0].type")).isEqualTo("MISE_SUPERIEURE_5_UNITES");
        assertThat(r.<Boolean>lire("$.avertissements[0].bloquant")).isFalse();
        assertThat(r.montant("$.avertissements[0].seuil")).isEqualByComparingTo("25");
        assertThat(r.<Boolean>lire("$.ticket.depassementLimite")).isFalse();
    }

    @Test
    void uniteEnPourcentageDeLaBankrollDuDebutDeMois() {
        // 200 € × 2 % = 4,00 € → seuil d'avertissement 20 €
        configurer("POURCENTAGE", "2", "");

        assertThat(creerSimple(SOIREE, "20", "2.00").attendu(201).<List<Object>>lire("$.avertissements")).isEmpty();
        assertThat(creerSimple(SOIREE, "21", "2.00").attendu(201).<List<Object>>lire("$.avertissements")).hasSize(1);
    }

    @Test
    void modifierRenvoieLesAvertissementsAuMemeFormatQueLaCreation() {
        configurer("FIXE", "5.00", "");
        long id = creerSimpleEnCours("30", "2.00");

        // mise inchangée (pas de revérification des limites) : l'avertissement est tout de même renvoyé
        Rep inchangee = put("/tickets/" + id, modif(SOIREE, "30", "")).attendu(200);
        assertThat(inchangee.<List<Object>>lire("$.avertissements")).hasSize(1);
        assertThat(inchangee.texte("$.avertissements[0].type")).isEqualTo("MISE_SUPERIEURE_5_UNITES");
        assertThat(inchangee.<Boolean>lire("$.avertissements[0].bloquant")).isFalse();
        assertThat(inchangee.montant("$.avertissements[0].seuil")).isEqualByComparingTo("25");
        assertThat(inchangee.montant("$.ticket.mise")).isEqualByComparingTo("30.00");

        // mise qui augmente (revérification) : même avertissement
        assertThat(put("/tickets/" + id, modif(SOIREE, "40", "")).attendu(200)
                .<List<Object>>lire("$.avertissements")).hasSize(1);

        // sous le seuil : aucun avertissement
        assertThat(put("/tickets/" + id, modif(SOIREE, "25", "")).attendu(200)
                .<List<Object>>lire("$.avertissements")).isEmpty();
    }

    @Test
    void unTicketRegleResteModifiableEtRenvoieSesAvertissements() {
        configurer("FIXE", "5.00", "");
        long id = creerSimpleEnCours("10", "2.00");
        regler(id, selections(id).getFirst(), "GAGNE").attendu(200);

        Rep r = put("/tickets/" + id, modif(SOIREE, "30", "")).attendu(200);

        assertThat(r.texte("$.ticket.statut")).isEqualTo("GAGNE");
        assertThat(r.montant("$.ticket.gainNet")).isEqualByComparingTo("30.00");
        assertThat(r.<List<Object>>lire("$.avertissements")).hasSize(1);
    }

    @Test
    void stopLossHebdoBloqueLesNouvellesMisesApresUnePerte() {
        configurer("FIXE", "25.00", ", \"stopLossHebdo\": 20");
        long perdu = creerSimpleEnCours("25", "2.00");
        regler(perdu, selections(perdu).getFirst(), "PERDU").attendu(200);

        Rep r = creerSimple("2026-11-28T19:30:00Z", "5", "2.00").problem(409);
        assertThat(r.texte("$.depassements[0].type")).isEqualTo("STOP_LOSS_HEBDO");
        assertThat(r.montant("$.depassements[0].valeur")).isEqualByComparingTo("25");

        post("/tickets", simple("2026-11-28T19:30:00Z", idCategorie("Confiance"), "5", "2.00",
                ", \"freebet\": true")).attendu(201);
        post("/tickets", simple("2026-11-28T19:30:00Z", idCategorie("Confiance"), "5", "2.00",
                ", \"depassementAccepte\": true, \"motifDepassement\": \"revanche\"")).attendu(201);
    }

    @Test
    void stopLossMensuelBloqueConfirmeEnregistreLeDrapeauEtSArreteALaFinDuMois() {
        configurer("FIXE", "25.00", ", \"stopLossMensuel\": 20");
        long perdu = creerSimpleEnCours("25", "2.00");
        regler(perdu, selections(perdu).getFirst(), "PERDU").attendu(200);
        long confiance = idCategorie("Confiance");

        Rep refus = post("/tickets", simple("2026-11-28T19:30:00Z", confiance, "5", "2.00", "")).problem(409);
        assertThat(refus.texte("$.depassements[0].type")).isEqualTo("STOP_LOSS_MENSUEL");
        assertThat(refus.montant("$.depassements[0].seuil")).isEqualByComparingTo("20");
        assertThat(refus.montant("$.depassements[0].valeur")).isEqualByComparingTo("25");

        post("/tickets", simple("2026-11-28T19:30:00Z", confiance, "5", "2.00",
                ", \"depassementAccepte\": true")).problem(409);
        Rep accepte = post("/tickets", simple("2026-11-28T19:30:00Z", confiance, "5", "2.00",
                ", \"depassementAccepte\": true, \"motifDepassement\": \"revanche\"")).attendu(201);
        assertThat(accepte.<Boolean>lire("$.ticket.depassementLimite")).isTrue();
        assertThat(accepte.texte("$.ticket.motifDepassement")).isEqualTo("revanche");

        // Le 1er décembre, nouveau mois : plus de blocage.
        assertThat(post("/tickets", simple("2026-12-01T19:30:00Z", confiance, "5", "2.00", "")).attendu(201)
                .<Boolean>lire("$.ticket.depassementLimite")).isFalse();
    }

    @Test
    void stopLossHebdoSArreteLeDimancheEtUnFreebetGagneNeLeCompensePas() {
        configurer("FIXE", "25.00", ", \"stopLossHebdo\": 20");
        long perdu = creerSimpleEnCours("25", "2.00");
        long freebet = creer(simple(SOIREE, idCategorie("Confiance"), "10", "3.00", ", \"freebet\": true"));
        regler(perdu, selections(perdu).getFirst(), "PERDU").attendu(200);
        regler(freebet, selections(freebet).getFirst(), "GAGNE").attendu(200); // +20 € de gain freebet

        // Dimanche 29/11 : encore la même semaine, la perte réelle de 25 € n'est pas compensée par le freebet.
        Rep refus = creerSimple("2026-11-29T19:30:00Z", "5", "2.00").problem(409);
        assertThat(refus.texte("$.depassements[0].type")).isEqualTo("STOP_LOSS_HEBDO");
        assertThat(refus.montant("$.depassements[0].valeur")).isEqualByComparingTo("25");

        // Lundi 30/11 : nouvelle semaine.
        creerSimple("2026-11-30T19:30:00Z", "5", "2.00").attendu(201);
    }

    // ---- lecture, liste, filtres ----

    @Test
    void lireUnTicketInconnuRenvoie404() {
        get("/tickets/12345").problem(404);
        get("/tickets/abc").problem(400);
    }

    @Test
    void listeFiltreePaginee() {
        configurer();
        long proposition = proposition("2026-11-20", "Foot", "Lens - Brest", "Résultat", "Lens", "1.60", 2);
        long fun = idCategorie("Fun");
        long confiance = idCategorie("Confiance");
        long a = creer(simple("2026-11-27T19:30:00Z", confiance, "10", "2.00", ""));
        long b = creer("""
                {"datePose": "2026-11-28T12:00:00Z", "categorieId": %d, "mise": 5, "coteFinale": 1.70,
                 "selections": [{"sport": "Tennis", "match": "Sinner - Alcaraz", "marche": "Vainqueur",
                                 "choix": "Sinner", "cote": 1.70}]}
                """.formatted(fun));
        long c = creer("""
                {"datePose": "2026-11-20T19:30:00Z", "categorieId": %d, "mise": 5,
                 "selections": [{"propositionId": %d}]}
                """.formatted(confiance, proposition));
        regler(a, selections(a).getFirst(), "GAGNE").attendu(200);

        assertThat(get("/tickets").attendu(200).<List<Integer>>lire("$.contenu[*].id"))
                .as("plus récents d'abord").containsExactly((int) b, (int) a, (int) c);
        assertThat(ids("?du=2026-11-25&au=2026-11-27")).containsExactly((int) a);
        assertThat(ids("?du=2026-11-28")).containsExactly((int) b);
        assertThat(ids("?au=2026-11-20")).containsExactly((int) c);
        assertThat(ids("?categorieId=" + fun)).containsExactly((int) b);
        assertThat(ids("?statut=GAGNE")).containsExactly((int) a);
        assertThat(ids("?statut=EN_COURS")).containsExactly((int) b, (int) c);
        assertThat(ids("?sport=tennis")).containsExactly((int) b);
        assertThat(ids("?sport=Foot")).containsExactly((int) a, (int) c);
        assertThat(ids("?origine=SKILL")).containsExactly((int) c);
        assertThat(ids("?origine=PERSO&statut=EN_COURS")).containsExactly((int) b);
        assertThat(ids("?origine=MIXTE")).isEmpty();

        Rep page0 = get("/tickets?taille=2&page=0").attendu(200);
        assertThat(page0.<List<Integer>>lire("$.contenu[*].id")).containsExactly((int) b, (int) a);
        assertThat(page0.<Integer>lire("$.total")).isEqualTo(3);
        assertThat(page0.<Integer>lire("$.totalPages")).isEqualTo(2);
        assertThat(get("/tickets?taille=2&page=1").<List<Integer>>lire("$.contenu[*].id")).containsExactly((int) c);

        get("/tickets?statut=PERIME").problem(400);
        get("/tickets?du=hier").problem(400);
    }

    @Test
    void filtreFreebetPourLaMiseParDefaut() {
        configurer();
        long confiance = idCategorie("Confiance");
        long reel = creer(simple("2026-11-27T19:30:00Z", confiance, "10", "2.00", ""));
        long freebet = creer(simple("2026-11-28T19:30:00Z", confiance, "5", "2.00", ", \"freebet\": true"));

        assertThat(ids("")).containsExactly((int) freebet, (int) reel);
        assertThat(ids("?freebet=false")).containsExactly((int) reel);
        assertThat(ids("?freebet=false&categorieId=" + confiance + "&taille=1"))
                .as("dernier ticket non freebet de la catégorie").containsExactly((int) reel);
        assertThat(ids("?freebet=true")).containsExactly((int) freebet);
    }

    private List<Integer> ids(String requete) {
        return get("/tickets" + requete).attendu(200).lire("$.contenu[*].id");
    }

    // ---- modification et suppression ----

    @Test
    void modifierRecalculeJourneeStatutEtGainNet() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");
        regler(id, selections(id).getFirst(), "GAGNE").attendu(200);
        assertThat(ticket(id).montant("$.gainNet")).isEqualByComparingTo("10.00");

        Rep r = put("/tickets/" + id, """
                {"datePose": "2026-11-28T01:00:00Z", "categorieId": %d, "mise": 20, "freebet": false,
                 "coteFinale": 3.00, "boost": true, "ressenti": "CONTRE_ANALYSE", "note": "corrigé"}
                """.formatted(idCategorie("Fun"))).attendu(200);

        assertThat(r.montant("$.ticket.gainNet")).isEqualByComparingTo("40.00");
        assertThat(r.texte("$.ticket.statut")).isEqualTo("GAGNE");
        assertThat(r.texte("$.ticket.journeeJeu")).isEqualTo("2026-11-27");
        assertThat(r.texte("$.ticket.categorie.libelle")).isEqualTo("Fun");
        assertThat(r.<Boolean>lire("$.ticket.boost")).isTrue();
        assertThat(r.texte("$.ticket.ressenti")).isEqualTo("CONTRE_ANALYSE");
        assertThat(r.texte("$.ticket.note")).isEqualTo("corrigé");

        put("/tickets/" + id, """
                {"datePose": "2026-11-28T10:00:00Z", "categorieId": %d, "mise": 20, "freebet": true,
                 "coteFinale": 3.00}
                """.formatted(idCategorie("Fun"))).attendu(200);
        assertThat(ticket(id).texte("$.journeeJeu")).isEqualTo("2026-11-28");
    }

    @Test
    void modifierValideEtRepereLesInconnus() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");

        put("/tickets/" + id, "{\"mise\": -1}").problem(400);
        put("/tickets/" + id, """
                {"datePose": "2026-11-28T10:00:00Z", "categorieId": 99999, "mise": 5, "coteFinale": 2.0}
                """).problem(400);
        put("/tickets/9999", """
                {"datePose": "2026-11-28T10:00:00Z", "categorieId": %d, "mise": 5, "coteFinale": 2.0}
                """.formatted(idCategorie("Fun"))).problem(404);
    }

    @Test
    void supprimerEmporteLesSelections() {
        configurer();
        long id = creerCombine3("5");

        delete("/tickets/" + id).attendu(204);

        get("/tickets/" + id).problem(404);
        delete("/tickets/" + id).problem(404);
        assertThat(get("/tickets").<Integer>lire("$.total")).isZero();
    }

    // ---- cote prise et variante « + remplaçant » (lot 10) ----

    @Test
    void laSelectionGardeLaCoteReellementPriseEtLaCoteDuJournalEnSnapshot() {
        configurer("FIXE", "5.00", "");
        long krstovic = proposition("2026-11-27", "Football", "Lecce - Atalanta", "Buteur", "Nikola Krstovic", "1.83", 2);
        caracteriserProposition(krstovic, "Joueur", "⚠️", "Skill v3", "Buteur");

        Rep r = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 0.50, "coteFinale": 1.72,
                 "selections": [{"propositionId": %d, "cote": 1.72, "remplacant": true}]}
                """.formatted(SOIREE, idCategorie("Fun"), krstovic)).attendu(201);
        long id = r.<Integer>lire("$.ticket.id");

        assertThat(r.montant("$.ticket.selections[0].coteProposee")).isEqualByComparingTo("1.83");
        assertThat(r.montant("$.ticket.selections[0].cote")).isEqualByComparingTo("1.72");
        assertThat(r.<Boolean>lire("$.ticket.selections[0].remplacant")).isTrue();
        assertThat(r.texte("$.ticket.selections[0].choix")).isEqualTo("Nikola Krstovic (ou son remplaçant)");

        regler(id, selections(id).getFirst(), "GAGNE").attendu(200);

        Rep apres = ticket(id);
        assertThat(apres.montant("$.gainNet")).isEqualByComparingTo("0.36");
        assertThat(apres.montant("$.selections[0].cote")).isEqualByComparingTo("1.72");
        assertThat(apres.montant("$.selections[0].coteProposee")).isEqualByComparingTo("1.83");
    }

    @Test
    void sansCoteSaisieLaSelectionLieeReprendLaCoteDuJournal() {
        configurer();
        long p = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);

        Rep r = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 5, "selections": [{"propositionId": %d}]}
                """.formatted(SOIREE, idCategorie("Phare"), p)).attendu(201);

        assertThat(r.montant("$.ticket.selections[0].cote")).isEqualByComparingTo("1.55");
        assertThat(r.montant("$.ticket.selections[0].coteProposee")).isEqualByComparingTo("1.55");
        assertThat(r.<Boolean>lire("$.ticket.selections[0].remplacant")).isFalse();
        assertThat(r.texte("$.ticket.selections[0].choix")).isEqualTo("PSG");
    }

    @Test
    void uneSelectionPersoN_aPasDeCoteProposee() {
        configurer();

        Rep r = creerSimple(SOIREE, "10", "1.85").attendu(201);

        assertThat(r.texte("$.ticket.selections[0].coteProposee")).isNull();
    }

    @Test
    void lAjoutEtLeRetraitDeLaVarianteRemplacantSurUnTicketExistant() {
        configurer();
        long p = proposition("2026-11-27", "Football", "Lecce - Atalanta", "Buteur", "Nikola Krstovic", "1.83", 2);
        long id = creer("""
                {"datePose": "%s", "categorieId": %d, "mise": 1,
                 "selections": [{"propositionId": %d, "cote": 1.80}]}
                """.formatted(SOIREE, idCategorie("Fun"), p));
        int selection = selections(id).getFirst();

        put("/tickets/" + id, modifRemplacant(id, selection, "1.72", "true")).attendu(200);
        Rep avec = ticket(id);
        assertThat(avec.<Boolean>lire("$.selections[0].remplacant")).isTrue();
        assertThat(avec.texte("$.selections[0].choix")).isEqualTo("Nikola Krstovic (ou son remplaçant)");
        assertThat(avec.montant("$.selections[0].cote")).isEqualByComparingTo("1.72");
        assertThat(avec.montant("$.selections[0].coteProposee")).as("le snapshot ne bouge pas").isEqualByComparingTo("1.83");

        // idempotent : renvoyer true ne double pas le suffixe
        put("/tickets/" + id, modifRemplacant(id, selection, "1.72", "true")).attendu(200);
        assertThat(ticket(id).texte("$.selections[0].choix")).isEqualTo("Nikola Krstovic (ou son remplaçant)");

        put("/tickets/" + id, modifRemplacant(id, selection, "1.80", "false")).attendu(200);
        Rep sans = ticket(id);
        assertThat(sans.<Boolean>lire("$.selections[0].remplacant")).isFalse();
        assertThat(sans.texte("$.selections[0].choix")).isEqualTo("Nikola Krstovic");

        // remplacant absent : inchangé
        put("/tickets/" + id, modifRemplacant(id, selection, "1.80", null)).attendu(200);
        assertThat(ticket(id).<Boolean>lire("$.selections[0].remplacant")).isFalse();
    }

    private String modifRemplacant(long ticketId, int selection, String cote, String remplacant) {
        return """
                {"datePose": "%s", "categorieId": %d, "mise": 1, "coteFinale": %s,
                 "selections": [{"id": %d, "cote": %s %s}]}
                """.formatted(SOIREE, idCategorie("Fun"), cote, selection, cote,
                remplacant == null ? "" : ", \"remplacant\": " + remplacant);
    }

    // ---- règlement des sélections ----

    @Test
    void combineGagneDonneLeGainNetDeLAnnexe() {
        configurer();
        long id = creerCombine3("5");
        List<Integer> sel = selections(id);

        assertThat(regler(id, sel.get(0), "GAGNE").attendu(200).texte("$.statut")).isEqualTo("EN_COURS");
        assertThat(regler(id, sel.get(1), "GAGNE").texte("$.gainNet")).isNull();
        Rep fin = regler(id, sel.get(2), "GAGNE").attendu(200);

        assertThat(fin.texte("$.statut")).isEqualTo("GAGNE");
        assertThat(fin.montant("$.gainNet")).isEqualByComparingTo("18.10"); // cas 3
        assertThat(fin.texte("$.selections[0].resultat")).isEqualTo("GAGNE");
        assertThat(fin.<Boolean>lire("$.selections[0].resultatImporte")).isFalse();
    }

    @Test
    void uneSeuleSelectionPerdueEstFataleSeule() {
        configurer();
        long id = creerCombine3("5");
        List<Integer> sel = selections(id);
        regler(id, sel.get(0), "GAGNE").attendu(200);
        regler(id, sel.get(1), "GAGNE").attendu(200);

        Rep r = regler(id, sel.get(2), "PERDU").attendu(200);

        assertThat(r.texte("$.statut")).isEqualTo("PERDU");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("-5.00");
        assertThat(r.texte("$.selections[2].fataleSeule")).isEqualTo("true");
        assertThat(r.texte("$.selections[0].fataleSeule")).isEqualTo("false");

        Rep deux = regler(id, sel.get(0), "PERDU").attendu(200);
        assertThat(deux.<List<Boolean>>lire("$.selections[*].fataleSeule")).containsOnly(false);
    }

    @Test
    void selectionAnnuleeDonneUneCoteEstimeeSansToucherLaCoteFinale() {
        configurer();
        long id = creerCombine3("5");
        List<Integer> sel = selections(id);
        regler(id, sel.get(0), "GAGNE").attendu(200);
        regler(id, sel.get(2), "GAGNE").attendu(200);

        Rep r = regler(id, sel.get(1), "ANNULE").attendu(200);

        assertThat(r.texte("$.statut")).isEqualTo("GAGNE");
        assertThat(r.montant("$.coteEstimee")).isEqualByComparingTo("2.31"); // 4,62 / 2,00
        assertThat(r.montant("$.coteFinale")).isEqualByComparingTo("4.62");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("18.10");
    }

    @Test
    void toutesAnnuleesDonneRembourse() {
        configurer();
        long id = creerCombine3("5");

        tout(id, "ANNULE");

        Rep r = ticket(id);
        assertThat(r.texte("$.statut")).isEqualTo("REMBOURSE");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("0.00");
    }

    @Test
    void remettreEnAttenteRepasseEnCoursSansGainNet() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");
        int selection = selections(id).getFirst();
        regler(id, selection, "PERDU").attendu(200);

        Rep r = regler(id, selection, "EN_ATTENTE").attendu(200);

        assertThat(r.texte("$.statut")).isEqualTo("EN_COURS");
        assertThat(r.texte("$.gainNet")).isNull();
    }

    @Test
    void reglerValideLesIdentifiantsEtLeResultat() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");
        int selection = selections(id).getFirst();

        regler(id, 99999, "GAGNE").problem(404);
        regler(99999, selection, "GAGNE").problem(404);
        regler(id, selection, "REMBOURSE").problem(400);
        put("/tickets/" + id + "/selections/" + selection + "/resultat", "{}").problem(400);
    }

    @Test
    void simpleGagneEtPerduAvecLesGainsNetsDeLAnnexe() {
        configurer();
        long gagne = creerSimpleEnCours("10", "1.85");
        long perdu = creerSimpleEnCours("10", "1.85");

        assertThat(regler(gagne, selections(gagne).getFirst(), "GAGNE").montant("$.gainNet"))
                .isEqualByComparingTo("8.50"); // cas 1
        assertThat(regler(perdu, selections(perdu).getFirst(), "PERDU").montant("$.gainNet"))
                .isEqualByComparingTo("-10.00"); // cas 2
    }

    @Test
    void freebetGagneEtPerdu() {
        configurer();
        long categorie = idCategorie("Confiance");
        long gagne = creer(simple(SOIREE, categorie, "10", "2.00", ", \"freebet\": true"));
        long perdu = creer(simple(SOIREE, categorie, "10", "2.00", ", \"freebet\": true"));

        assertThat(regler(gagne, selections(gagne).getFirst(), "GAGNE").montant("$.gainNet"))
                .isEqualByComparingTo("10.00"); // cas 8
        assertThat(regler(perdu, selections(perdu).getFirst(), "PERDU").montant("$.gainNet"))
                .isEqualByComparingTo("0.00"); // cas 9
    }

    // ---- cash out, gain crédité, annulation, retour au statut dérivé ----

    @Test
    void cashOutDonneLeGainNetEtResisteAuReglementDesSelections() {
        configurer();
        long id = creerSimpleEnCours("10", "3.00");

        Rep r = post("/tickets/" + id + "/cash-out", "{\"montant\": 20}").attendu(200);
        assertThat(r.texte("$.statut")).isEqualTo("CASH_OUT");
        assertThat(r.montant("$.montantCashOut")).isEqualByComparingTo("20.00");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("10.00"); // cas 10

        Rep apres = regler(id, selections(id).getFirst(), "PERDU").attendu(200);
        assertThat(apres.texte("$.statut")).as("cas 15 : CASH_OUT manuel non écrasé").isEqualTo("CASH_OUT");
        assertThat(apres.montant("$.gainNet")).isEqualByComparingTo("10.00");
    }

    @Test
    void cashOutValideLeMontant() {
        configurer();
        long id = creerSimpleEnCours("10", "3.00");

        post("/tickets/" + id + "/cash-out", "{\"montant\": -1}").problem(400);
        post("/tickets/" + id + "/cash-out", "{}").problem(400);
        post("/tickets/9999/cash-out", "{\"montant\": 5}").problem(404);
    }

    @Test
    void gainCrediteRemplaceLeCalculPourUnTicketGagne() {
        configurer();
        long id = creerSimpleEnCours("10", "4.50");

        Rep enCours = put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": 47.30}").problem(409);
        assertThat(enCours.texte("$.type")).isEqualTo("gain-credite-non-applicable");

        regler(id, selections(id).getFirst(), "GAGNE").attendu(200);
        Rep r = put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": 47.30}").attendu(200);
        assertThat(r.montant("$.gainCredite")).isEqualByComparingTo("47.30");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("37.30"); // cas 11

        Rep efface = put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": null}").attendu(200);
        assertThat(efface.texte("$.gainCredite")).isNull();
        assertThat(efface.montant("$.gainNet")).isEqualByComparingTo("35.00");

        put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": -3}").problem(400);
    }

    @Test
    void gainCrediteSaisiPuisSelectionPerdueDonneMoinsLaMiseEtEfface() {
        configurer();
        long id = creerSimpleEnCours("10", "4.50");
        int selection = selections(id).getFirst();
        regler(id, selection, "GAGNE").attendu(200);
        put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": 47.30}").attendu(200);

        Rep r = regler(id, selection, "PERDU").attendu(200);

        assertThat(r.texte("$.statut")).isEqualTo("PERDU");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("-10.00");
        assertThat(r.texte("$.gainCredite")).isNull();
        regler(id, selection, "GAGNE").attendu(200);
        assertThat(ticket(id).montant("$.gainNet")).as("l'ancien montant n'est pas revenu").isEqualByComparingTo("35.00");
    }

    @Test
    void gainCrediteRefuseSurCashOutEtAnnule() {
        configurer();
        long id = creerSimpleEnCours("10", "3.00");
        post("/tickets/" + id + "/cash-out", "{\"montant\": 20}").attendu(200);
        put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": 30}").problem(409);

        post("/tickets/" + id + "/annulation", null).attendu(200);
        put("/tickets/" + id + "/gain-credite", "{\"gainCredite\": 30}").problem(409);
        put("/tickets/9999/gain-credite", "{\"gainCredite\": 30}").problem(404);
    }

    @Test
    void annulationPoseLeStatutManuelAnnule() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");

        Rep r = post("/tickets/" + id + "/annulation", null).attendu(200);

        assertThat(r.texte("$.statut")).isEqualTo("ANNULE");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("0.00");
        assertThat(regler(id, selections(id).getFirst(), "GAGNE").texte("$.statut")).isEqualTo("ANNULE");
        post("/tickets/9999/annulation", null).problem(404);
    }

    @Test
    void retourAuStatutDeriveApresUnCashOutPoseParErreur() {
        configurer();
        long id = creerSimpleEnCours("10", "3.00");
        post("/tickets/" + id + "/cash-out", "{\"montant\": 20}").attendu(200);

        Rep enCours = post("/tickets/" + id + "/statut-derive", null).attendu(200);
        assertThat(enCours.texte("$.statut")).isEqualTo("EN_COURS");
        assertThat(enCours.texte("$.montantCashOut")).isNull();
        assertThat(enCours.texte("$.gainNet")).isNull();

        post("/tickets/" + id + "/cash-out", "{\"montant\": 20}").attendu(200);
        regler(id, selections(id).getFirst(), "GAGNE").attendu(200);
        Rep gagne = post("/tickets/" + id + "/statut-derive", null).attendu(200);
        assertThat(gagne.texte("$.statut")).isEqualTo("GAGNE");
        assertThat(gagne.texte("$.montantCashOut")).isNull();
        assertThat(gagne.montant("$.gainNet")).isEqualByComparingTo("20.00");
    }

    @Test
    void retourAuStatutDeriveApresUneAnnulationPoseeParErreur() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");
        regler(id, selections(id).getFirst(), "PERDU").attendu(200);
        post("/tickets/" + id + "/annulation", null).attendu(200);

        Rep r = post("/tickets/" + id + "/statut-derive", null).attendu(200);

        assertThat(r.texte("$.statut")).isEqualTo("PERDU");
        assertThat(r.montant("$.gainNet")).isEqualByComparingTo("-10.00");
    }

    @Test
    void retourAuStatutDeriveRefuseSiLeStatutEstDejaDerive() {
        configurer();
        long id = creerSimpleEnCours("10", "2.00");

        Rep r = post("/tickets/" + id + "/statut-derive", null).problem(409);

        assertThat(r.texte("$.type")).isEqualTo("statut-non-manuel");
        post("/tickets/9999/statut-derive", null).problem(404);
    }

    // ---- lot 3 bis : cadre de mise à la modification ----

    private String modif(String datePose, String mise, String extras) {
        return """
                {"datePose": "%s", "categorieId": %d, "mise": %s, "coteFinale": 2.00 %s}
                """.formatted(datePose, idCategorie("Confiance"), mise, extras);
    }

    @Test
    void passerLaMiseDe5a50AuDessusDuPlafondRenvoie409() {
        configurer("FIXE", "100.00", ", \"plafondSoiree\": 30");
        long id = creerSimpleEnCours("5", "2.00");

        Rep refus = put("/tickets/" + id, modif(SOIREE, "50", "")).problem(409);

        assertThat(refus.texte("$.type")).isEqualTo("depassement-limite");
        assertThat(refus.texte("$.depassements[0].type")).isEqualTo("PLAFOND_SOIREE");
        assertThat(refus.montant("$.depassements[0].valeur")).as("le ticket n'est pas compté deux fois")
                .isEqualByComparingTo("50");
        assertThat(ticket(id).montant("$.mise")).isEqualByComparingTo("5.00");

        put("/tickets/" + id, modif(SOIREE, "50", ", \"depassementAccepte\": true")).problem(409);
        Rep accepte = put("/tickets/" + id, modif(SOIREE, "50",
                ", \"depassementAccepte\": true, \"motifDepassement\": \"gros match\"")).attendu(200);
        assertThat(accepte.<Boolean>lire("$.ticket.depassementLimite")).isTrue();
        assertThat(accepte.texte("$.ticket.motifDepassement")).isEqualTo("gros match");
        assertThat(accepte.montant("$.ticket.mise")).isEqualByComparingTo("50.00");
    }

    @Test
    void leTicketModifieNEstPasCompteDansSesPropresExistants() {
        configurer("FIXE", "100.00", ", \"plafondSoiree\": 30");
        long id = creerSimpleEnCours("25", "2.00");

        // 25 → 28 : seul, 28 ≤ 30 (compté deux fois, ce serait 53)
        put("/tickets/" + id, modif(SOIREE, "28", "")).attendu(200);
        creerSimpleEnCours("2", "2.00");
        put("/tickets/" + id, modif(SOIREE, "29", "")).problem(409);
    }

    @Test
    void baisseDeMiseEtFreebetNeDeclenchentPasLaVerification() {
        configurer("FIXE", "100.00", ", \"plafondSoiree\": 30");
        long id = post("/tickets", simple(SOIREE, idCategorie("Confiance"), "40", "2.00",
                ", \"depassementAccepte\": true, \"motifDepassement\": \"derby\"")).attendu(201)
                .<Integer>lire("$.ticket.id");

        put("/tickets/" + id, modif(SOIREE, "35", "")).attendu(200);
        put("/tickets/" + id, modif(SOIREE, "80", ", \"freebet\": true")).attendu(200);
        assertThat(ticket(id).<Boolean>lire("$.depassementLimite")).as("drapeau conservé").isTrue();
        put("/tickets/" + id, modif(SOIREE, "80", "")).problem(409);
    }

    @Test
    void changerDeJourneeDeJeuReverifieLePlafond() {
        configurer("FIXE", "100.00", ", \"plafondSoiree\": 30");
        long a = creerSimpleEnCours("20", "2.00");
        creer(simple("2026-11-28T19:30:00Z", idCategorie("Confiance"), "20", "2.00", ""));

        Rep refus = put("/tickets/" + a, modif("2026-11-28T20:00:00Z", "20", "")).problem(409);
        assertThat(refus.montant("$.depassements[0].valeur")).isEqualByComparingTo("40");
        // même journée de jeu, même mise : aucune revérification
        put("/tickets/" + a, modif("2026-11-27T20:00:00Z", "20", "")).attendu(200);
    }

    // ---- lot 3 bis : édition des sélections ----

    @Test
    void editerLesSelectionsAjouteSupprimeModifieEtReordonne() {
        configurer();
        long id = creerCombine3("5");
        List<Integer> s = selections(id);
        regler(id, s.get(0), "GAGNE").attendu(200);
        regler(id, s.get(1), "GAGNE").attendu(200);

        Rep r = put("/tickets/" + id, modif(SOIREE, "5", """
                , "selections": [
                  {"id": %d, "cote": 1.60, "choix": "A bis"},
                  {"id": %d},
                  {"sport": "Foot", "match": "G - H", "marche": "BTTS", "choix": "Oui", "cote": 1.20}]
                """.formatted(s.get(0), s.get(1)))).attendu(200);

        assertThat(r.<Integer>lire("$.ticket.nbSelections")).isEqualTo(3);
        assertThat(r.<List<Integer>>lire("$.ticket.selections[*].ordre")).containsExactly(1, 2, 3);
        assertThat(r.<List<Integer>>lire("$.ticket.selections[*].id").subList(0, 2)).containsExactly(s.get(0), s.get(1));
        assertThat(r.<List<Integer>>lire("$.ticket.selections[*].id")).doesNotContain(s.get(2));
        assertThat(r.texte("$.ticket.selections[0].choix")).isEqualTo("A bis");
        assertThat(r.texte("$.ticket.selections[0].match")).as("champ absent = inchangé").isEqualTo("A - B");
        assertThat(r.montant("$.ticket.selections[0].cote")).isEqualByComparingTo("1.60");
        assertThat(r.texte("$.ticket.selections[0].resultat")).as("résultat conservé").isEqualTo("GAGNE");
        assertThat(r.texte("$.ticket.selections[2].resultat")).isEqualTo("EN_ATTENTE");
        assertThat(r.texte("$.ticket.statut")).isEqualTo("EN_COURS");

        // On retire la sélection en attente : le ticket est réglé, statut et gain net recalculés.
        int nouvelle = r.<Integer>lire("$.ticket.selections[2].id");
        Rep reglé = put("/tickets/" + id, modif(SOIREE, "5", """
                , "selections": [{"id": %d}, {"id": %d}]
                """.formatted(s.get(1), s.get(0)))).attendu(200);
        assertThat(reglé.texte("$.ticket.statut")).isEqualTo("GAGNE");
        assertThat(reglé.montant("$.ticket.gainNet")).isEqualByComparingTo("5.00"); // 5 × (2,00 − 1)
        assertThat(reglé.<List<Integer>>lire("$.ticket.selections[*].id")).containsExactly(s.get(1), s.get(0))
                .doesNotContain(nouvelle);
        assertThat(reglé.<List<Integer>>lire("$.ticket.selections[*].ordre")).containsExactly(1, 2);
    }

    @Test
    void editerLesSelectionsRecalculeLOrigine() {
        configurer();
        long proposition = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);
        long id = creerSimpleEnCours("5", "2.00");
        int perso = selections(id).getFirst();
        assertThat(ticket(id).texte("$.origine")).isEqualTo("PERSO");

        Rep r = put("/tickets/" + id, modif(SOIREE, "5", """
                , "selections": [{"id": %d}, {"propositionId": %d}]
                """.formatted(perso, proposition))).attendu(200);

        assertThat(r.texte("$.ticket.origine")).isEqualTo("MIXTE");
        assertThat(r.texte("$.ticket.selections[1].versionSkill")).isEqualTo("Skill v3");
    }

    @Test
    void editionDesSelectionsRefuseLesCasInvalides() {
        configurer();
        long id = creerCombine3("5");
        long autre = creerSimpleEnCours("5", "2.00");
        List<Integer> s = selections(id);
        int etrangere = selections(autre).getFirst();
        long proposition = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);

        put("/tickets/" + id, modif(SOIREE, "5", ", \"selections\": []")).problem(400);
        put("/tickets/" + id, modif(SOIREE, "5", ", \"selections\": [{\"id\": " + etrangere + "}]")).problem(400);
        put("/tickets/" + id, modif(SOIREE, "5", ", \"selections\": [{\"id\": " + s.get(0) + "}, {\"id\": "
                + s.get(0) + "}]")).problem(400);
        put("/tickets/" + id, modif(SOIREE, "5", ", \"selections\": [{\"id\": " + s.get(0)
                + ", \"propositionId\": " + proposition + "}]")).problem(400);
        put("/tickets/" + id, modif(SOIREE, "5", ", \"selections\": [{\"match\": \"X - Y\"}]")).problem(400);
        put("/tickets/" + id, modif(SOIREE, "5", ", \"selections\": [{\"id\": " + s.get(0) + ", \"cote\": 1.0}]"))
                .problem(400);
        assertThat(selections(id)).as("rien n'a changé").containsExactlyElementsOf(s);
    }

    @Test
    void sansListeDeSelectionsLesSelectionsRestentInchangees() {
        configurer();
        long id = creerCombine3("5");
        List<Integer> s = selections(id);

        put("/tickets/" + id, modif(SOIREE, "5", ", \"note\": \"x\"")).attendu(200);

        assertThat(selections(id)).containsExactlyElementsOf(s);
    }

    // ---- lot 3 bis : report du résultat à la liaison ----

    @Test
    void ticketSaisiApresLeMatchEstRegleImmediatement() {
        configurer();
        long gagnee = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);
        long perdue = proposition("2026-11-27", "Foot", "Lyon - Nice", "Résultat", "Lyon", "1.60", 3);
        long remboursee = proposition("2026-11-27", "Foot", "Lens - Brest", "Résultat", "Lens", "1.70", 4);
        resultatProposition(gagnee, "GAGNE");
        resultatProposition(perdue, "PERDU");
        resultatProposition(remboursee, "REMBOURSE");
        long confiance = idCategorie("Confiance");

        Rep g = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 10, "selections": [{"propositionId": %d}]}
                """.formatted(SOIREE, confiance, gagnee)).attendu(201);
        assertThat(g.texte("$.ticket.statut")).isEqualTo("GAGNE");
        assertThat(g.montant("$.ticket.gainNet")).isEqualByComparingTo("5.50");
        assertThat(g.texte("$.ticket.selections[0].resultat")).isEqualTo("GAGNE");
        assertThat(g.<Boolean>lire("$.ticket.selections[0].resultatImporte")).isTrue();

        Rep p = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 10, "selections": [{"propositionId": %d}]}
                """.formatted(SOIREE, confiance, perdue)).attendu(201);
        assertThat(p.texte("$.ticket.statut")).isEqualTo("PERDU");
        assertThat(p.montant("$.ticket.gainNet")).isEqualByComparingTo("-10.00");

        Rep r = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 10, "selections": [{"propositionId": %d}]}
                """.formatted(SOIREE, confiance, remboursee)).attendu(201);
        assertThat(r.texte("$.ticket.selections[0].resultat")).isEqualTo("ANNULE");
        assertThat(r.texte("$.ticket.statut")).isEqualTo("REMBOURSE");
        assertThat(r.montant("$.ticket.gainNet")).isEqualByComparingTo("0.00");
    }

    @Test
    void combineMelangeantSelectionResolueEtEnAttenteResteEnCours() {
        configurer();
        long gagnee = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);
        long attente = proposition("2026-11-27", "Foot", "Lyon - Nice", "Résultat", "Lyon", "1.60", 3);
        resultatProposition(gagnee, "GAGNE");

        Rep r = post("/tickets", """
                {"datePose": "%s", "categorieId": %d, "mise": 10,
                 "selections": [{"propositionId": %d}, {"propositionId": %d}]}
                """.formatted(SOIREE, idCategorie("Confiance"), gagnee, attente)).attendu(201);

        assertThat(r.texte("$.ticket.statut")).isEqualTo("EN_COURS");
        assertThat(r.texte("$.ticket.selections[0].resultat")).isEqualTo("GAGNE");
        assertThat(r.<Boolean>lire("$.ticket.selections[0].resultatImporte")).isTrue();
        assertThat(r.texte("$.ticket.selections[1].resultat")).isEqualTo("EN_ATTENTE");
        assertThat(r.<Boolean>lire("$.ticket.selections[1].resultatImporte")).isFalse();
    }

    @Test
    void ajoutDUneSelectionLieeDejaResolueAppliqueLeResultat() {
        configurer();
        long gagnee = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);
        resultatProposition(gagnee, "GAGNE");
        long id = creerSimpleEnCours("10", "2.00");
        regler(id, selections(id).getFirst(), "GAGNE").attendu(200);

        Rep r = put("/tickets/" + id, modif(SOIREE, "10", """
                , "selections": [{"id": %d}, {"propositionId": %d}]
                """.formatted(selections(id).getFirst(), gagnee))).attendu(200);

        assertThat(r.texte("$.ticket.selections[1].resultat")).isEqualTo("GAGNE");
        assertThat(r.<Boolean>lire("$.ticket.selections[1].resultatImporte")).isTrue();
        assertThat(r.<Boolean>lire("$.ticket.selections[0].resultatImporte")).as("saisie manuelle").isFalse();
        assertThat(r.texte("$.ticket.statut")).isEqualTo("GAGNE");
    }
}
