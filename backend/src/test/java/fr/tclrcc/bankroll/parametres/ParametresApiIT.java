package fr.tclrcc.bankroll.parametres;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;

class ParametresApiIT extends AbstractApiIT {

    @Test
    void nonConfigureTantQuAucuneLigneNExiste() {
        Rep r = get("/parametres").attendu(200);

        assertThat(r.<Boolean>lire("$.configure")).isFalse();
        assertThat(r.corps()).isEqualTo("{\"configure\":false}");
    }

    @Test
    void lePremierPutCreeLaLigneEtLesSuivantsLaModifient() {
        Rep cree = put("/parametres", """
                {"capitalInitial": 263, "dateDebut": "2026-11-01", "modeUnite": "POURCENTAGE", "valeurUnite": 2,
                 "plafondSoiree": 30, "stopLossHebdo": 40}
                """).attendu(200);
        assertThat(cree.<Boolean>lire("$.configure")).isTrue();

        Rep lu = get("/parametres").attendu(200);
        assertThat(lu.<Boolean>lire("$.configure")).isTrue();
        assertThat(lu.montant("$.capitalInitial")).isEqualByComparingTo("263");
        assertThat(lu.texte("$.modeUnite")).isEqualTo("POURCENTAGE");
        assertThat(lu.montant("$.plafondSoiree")).isEqualByComparingTo("30");
        assertThat(lu.texte("$.stopLossMensuel")).isNull();

        put("/parametres", """
                {"capitalInitial": 300, "dateDebut": "2026-11-01", "modeUnite": "FIXE", "valeurUnite": 5,
                 "stopLossMensuel": 80}
                """).attendu(200);
        Rep modifie = get("/parametres").attendu(200);
        assertThat(modifie.montant("$.capitalInitial")).isEqualByComparingTo("300");
        assertThat(modifie.texte("$.modeUnite")).isEqualTo("FIXE");
        assertThat(modifie.texte("$.plafondSoiree")).as("limite retirée").isNull();
        assertThat(modifie.montant("$.stopLossMensuel")).isEqualByComparingTo("80");
    }

    @Test
    void validationDesChampsEnProblemDetail() {
        Rep r = put("/parametres", """
                {"capitalInitial": -1, "modeUnite": "FIXE", "valeurUnite": 0, "plafondSoiree": -5}
                """).problem(400);

        assertThat(r.texte("$.erreurs.capitalInitial")).isNotBlank();
        assertThat(r.texte("$.erreurs.dateDebut")).isNotBlank();
        assertThat(r.texte("$.erreurs.valeurUnite")).isNotBlank();
        assertThat(r.texte("$.erreurs.plafondSoiree")).isNotBlank();
        assertThat(get("/parametres").corps()).isEqualTo("{\"configure\":false}");
    }

    @Test
    void modeUniteInconnuEstRefuse() {
        put("/parametres", """
                {"capitalInitial": 10, "dateDebut": "2026-11-01", "modeUnite": "AUTRE", "valeurUnite": 5}
                """).problem(400);
    }
}
