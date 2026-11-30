package fr.tclrcc.bankroll.ticket.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Variante « + remplaçant » des familles Buteur et Décisif (SPEC §4.4). */
class RemplacantTest {

    @Test
    void ajouteLeSuffixeUneSeuleFois() {
        assertThat(Remplacant.ajouter("Nikola Krstovic")).isEqualTo("Nikola Krstovic (ou son remplaçant)");
        assertThat(Remplacant.ajouter("Nikola Krstovic (ou son remplaçant)"))
                .isEqualTo("Nikola Krstovic (ou son remplaçant)");
        assertThat(Remplacant.ajouter("  Krstovic  ")).isEqualTo("Krstovic (ou son remplaçant)");
    }

    @Test
    void retireLeSuffixeSIlEstPresent() {
        assertThat(Remplacant.retirer("Nikola Krstovic (ou son remplaçant)")).isEqualTo("Nikola Krstovic");
        assertThat(Remplacant.retirer("Nikola Krstovic")).isEqualTo("Nikola Krstovic");
        assertThat(Remplacant.retirer("Nikola Krstovic (OU SON REMPLAÇANT)")).isEqualTo("Nikola Krstovic");
    }

    @Test
    void detecteLeSuffixe() {
        assertThat(Remplacant.estPresent("Krstovic (ou son remplaçant)")).isTrue();
        assertThat(Remplacant.estPresent("Krstovic")).isFalse();
    }

    @Test
    void seulesLesFamillesButeurEtDecisifSontConcernees() {
        assertThat(Remplacant.familleConcernee("Buteur")).isTrue();
        assertThat(Remplacant.familleConcernee(" buteur ")).isTrue();
        assertThat(Remplacant.familleConcernee("Décisif")).isTrue();
        assertThat(Remplacant.familleConcernee("decisif")).isTrue();
        assertThat(Remplacant.familleConcernee("Buts du match")).isFalse();
        assertThat(Remplacant.familleConcernee("Résultat")).isFalse();
        assertThat(Remplacant.familleConcernee(null)).isFalse();
    }
}
