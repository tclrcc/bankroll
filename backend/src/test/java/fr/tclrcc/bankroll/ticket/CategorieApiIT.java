package fr.tclrcc.bankroll.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;

class CategorieApiIT extends AbstractApiIT {

    @Test
    void listeLesDixCategoriesInitialesDansLOrdre() {
        Rep r = get("/categories").attendu(200);

        List<String> libelles = r.lire("$[*].libelle");
        assertThat(libelles).hasSize(10).startsWith("Confiance", "Phare", "Fun").endsWith("Autre");
        assertThat(r.<List<Boolean>>lire("$[*].active")).doesNotContain(false);
    }

    @Test
    void creerAjouteEnFinDeListe() {
        Rep r = post("/categories", "{\"libelle\": \"  Combiné du week-end \"}").attendu(201);

        assertThat(r.entete("Location")).endsWith("/bankroll/api/categories/" + r.<Integer>lire("$.id"));
        assertThat(r.texte("$.libelle")).isEqualTo("Combiné du week-end");
        assertThat(r.<Integer>lire("$.ordre")).isEqualTo(11);
        assertThat(get("/categories").<List<String>>lire("$[*].libelle")).endsWith("Combiné du week-end");
    }

    @Test
    void libelleVideOuDoublonRefuses() {
        post("/categories", "{\"libelle\": \" \"}").problem(400);
        Rep doublon = post("/categories", "{\"libelle\": \"fun\"}").problem(409);
        assertThat(doublon.texte("$.type")).isEqualTo("categorie-existante");
    }

    @Test
    void desactiverRetireDeLaListeDesActives() {
        long fun = idCategorie("Fun");

        Rep r = put("/categories/" + fun, "{\"libelle\": \"Fun\", \"active\": false}").attendu(200);

        assertThat(r.<Boolean>lire("$.active")).isFalse();
        assertThat(get("/categories").<List<String>>lire("$[*].libelle")).contains("Fun");
        assertThat(get("/categories?actives=true").<List<String>>lire("$[*].libelle")).hasSize(9).doesNotContain("Fun");

        put("/categories/" + fun, "{\"libelle\": \"Fun\", \"active\": true}").attendu(200);
        assertThat(get("/categories?actives=true").<List<String>>lire("$[*].libelle")).hasSize(10);
    }

    @Test
    void renommerEtCategorieInconnue() {
        long autre = idCategorie("Autre");
        assertThat(put("/categories/" + autre, "{\"libelle\": \"Divers\", \"active\": true}").texte("$.libelle"))
                .isEqualTo("Divers");
        put("/categories/999999", "{\"libelle\": \"X\", \"active\": true}").problem(404);
        put("/categories/" + autre, "{\"libelle\": \"Fun\", \"active\": true}").problem(409);
    }

    @Test
    void reordonnerInverseLaListe() {
        List<Integer> ids = get("/categories").lire("$[*].id");
        List<Integer> inverse = ids.reversed();

        Rep r = put("/categories/ordre", "{\"ids\": " + inverse + "}").attendu(200);

        assertThat(r.<List<Integer>>lire("$[*].id")).isEqualTo(inverse);
        assertThat(get("/categories").<List<String>>lire("$[*].libelle")).startsWith("Autre", "Simple belle cote");
    }

    @Test
    void reordonnerExigeToutesLesCategories() {
        List<Integer> ids = get("/categories").lire("$[*].id");

        put("/categories/ordre", "{\"ids\": " + ids.subList(1, ids.size()) + "}").problem(400);
        put("/categories/ordre", "{\"ids\": []}").problem(400);
    }
}
