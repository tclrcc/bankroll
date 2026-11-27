package fr.tclrcc.bankroll.bankroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;

class MouvementApiIT extends AbstractApiIT {

    private static String mouvement(String date, String type, String montant) {
        return "{\"date\": \"%s\", \"type\": \"%s\", \"montant\": %s, \"commentaire\": \"test\"}"
                .formatted(date, type, montant);
    }

    @Test
    void crudComplet() {
        Rep cree = post("/mouvements", mouvement("2026-11-20", "DEPOT", "50")).attendu(201);
        long id = cree.<Integer>lire("$.id");
        assertThat(cree.entete("Location")).endsWith("/bankroll/api/mouvements/" + id);
        assertThat(cree.montant("$.montant")).isEqualByComparingTo("50.00");

        assertThat(get("/mouvements/" + id).attendu(200).texte("$.type")).isEqualTo("DEPOT");

        Rep modifie = put("/mouvements/" + id, """
                {"date": "2026-11-21", "type": "RETRAIT", "montant": 20, "commentaire": "corrigé"}
                """).attendu(200);
        assertThat(modifie.texte("$.type")).isEqualTo("RETRAIT");
        assertThat(modifie.texte("$.commentaire")).isEqualTo("corrigé");

        delete("/mouvements/" + id).attendu(204);
        get("/mouvements/" + id).problem(404);
        delete("/mouvements/" + id).problem(404);
        put("/mouvements/" + id, "{\"date\": \"2026-11-21\", \"type\": \"DEPOT\", \"montant\": 1}").problem(404);
    }

    @Test
    void listeFiltreeEtTriee() {
        post("/mouvements", mouvement("2026-11-10", "DEPOT", "50")).attendu(201);
        post("/mouvements", mouvement("2026-11-15", "FREEBET_RECU", "10")).attendu(201);
        post("/mouvements", mouvement("2026-12-01", "RETRAIT", "5")).attendu(201);

        assertThat(get("/mouvements").attendu(200).<List<String>>lire("$[*].type"))
                .containsExactly("RETRAIT", "FREEBET_RECU", "DEPOT");
        assertThat(get("/mouvements?du=2026-11-12&au=2026-11-30").<List<String>>lire("$[*].type"))
                .containsExactly("FREEBET_RECU");
        assertThat(get("/mouvements?type=DEPOT").<List<String>>lire("$[*].type")).containsExactly("DEPOT");
    }

    @Test
    void ajustementSigneMaisJamaisNul() {
        Rep negatif = post("/mouvements", mouvement("2026-11-20", "AJUSTEMENT", "-12.50")).attendu(201);
        assertThat(negatif.montant("$.montant")).isEqualByComparingTo("-12.50");

        post("/mouvements", mouvement("2026-11-20", "AJUSTEMENT", "0")).problem(400);
    }

    @Test
    void montantPositifExigePourLesAutresTypes() {
        post("/mouvements", mouvement("2026-11-20", "DEPOT", "0")).problem(400);
        post("/mouvements", mouvement("2026-11-20", "RETRAIT", "-5")).problem(400);
        post("/mouvements", mouvement("2026-11-20", "FREEBET_RECU", "-5")).problem(400);
        put("/mouvements/1", "{\"type\": \"DEPOT\"}").problem(400);
    }

    @Test
    void validationDesChamps() {
        Rep r = post("/mouvements", "{\"type\": \"DEPOT\"}").problem(400);

        assertThat(r.texte("$.erreurs.date")).isNotBlank();
        assertThat(r.texte("$.erreurs.montant")).isNotBlank();
        post("/mouvements", "{\"date\": \"2026-11-20\", \"type\": \"VIREMENT\", \"montant\": 5}").problem(400);
    }

    @Test
    void depotQuiDepasseLeBudgetMensuelEstRefuseSansConfirmation() {
        configurer("FIXE", "5.00", ", \"budgetDepotMensuel\": 100");
        post("/mouvements", mouvement("2026-11-02", "DEPOT", "80")).attendu(201);

        Rep refus = post("/mouvements", mouvement("2026-11-20", "DEPOT", "30")).problem(409);
        assertThat(refus.texte("$.type")).isEqualTo("depassement-limite");
        assertThat(refus.texte("$.depassements[0].type")).isEqualTo("BUDGET_DEPOT");
        assertThat(refus.montant("$.depassements[0].seuil")).isEqualByComparingTo("100");
        assertThat(refus.montant("$.depassements[0].valeur")).isEqualByComparingTo("110");
        assertThat(get("/mouvements").<List<Object>>lire("$")).hasSize(1);

        post("/mouvements", """
                {"date": "2026-11-20", "type": "DEPOT", "montant": 30, "depassementAccepte": true}
                """).problem(409);

        Rep accepte = post("/mouvements", """
                {"date": "2026-11-20", "type": "DEPOT", "montant": 30, "depassementAccepte": true,
                 "motifDepassement": "recalage du compte"}
                """).attendu(201);
        assertThat(accepte.texte("$.commentaire")).contains("recalage du compte");
    }

    @Test
    void budgetAppliqueParMoisCalendaire() {
        configurer("FIXE", "5.00", ", \"budgetDepotMensuel\": 100");
        post("/mouvements", mouvement("2026-10-30", "DEPOT", "90")).attendu(201);

        post("/mouvements", mouvement("2026-11-02", "DEPOT", "90")).attendu(201);
    }
}
