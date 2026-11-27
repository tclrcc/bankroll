package fr.tclrcc.bankroll.commun.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class JourneeDeJeuTest {

    @Test
    void cinqHeuresCinquanteNeufCompteDansLaVeille() {
        assertThat(JourneeDeJeu.de(paris(2026, 11, 28, 5, 59))).isEqualTo(LocalDate.of(2026, 11, 27));
    }

    @Test
    void sixHeuresOuvreLaNouvelleJournee() {
        assertThat(JourneeDeJeu.de(paris(2026, 11, 28, 6, 0))).isEqualTo(LocalDate.of(2026, 11, 28));
    }

    @Test
    void passageHeureEteSixHeuresLocalesOuvreLaJournee() {
        // 29/03/2026 : 02:00 → 03:00. Un calcul « instant − 6 h » se tromperait d'une heure.
        assertThat(JourneeDeJeu.de(paris(2026, 3, 29, 6, 0))).isEqualTo(LocalDate.of(2026, 3, 29));
        assertThat(JourneeDeJeu.de(paris(2026, 3, 29, 5, 30))).isEqualTo(LocalDate.of(2026, 3, 28));
    }

    @Test
    void passageHeureHiverSixHeuresLocalesOuvreLaJournee() {
        // 25/10/2026 : 03:00 → 02:00.
        assertThat(JourneeDeJeu.de(paris(2026, 10, 25, 6, 0))).isEqualTo(LocalDate.of(2026, 10, 25));
        assertThat(JourneeDeJeu.de(paris(2026, 10, 25, 5, 59))).isEqualTo(LocalDate.of(2026, 10, 24));
    }

    @Test
    void bornesDeLaJournee() {
        LocalDate journee = LocalDate.of(2026, 11, 27);

        assertThat(JourneeDeJeu.debut(journee)).isEqualTo(paris(2026, 11, 27, 6, 0));
        assertThat(JourneeDeJeu.fin(journee)).isEqualTo(paris(2026, 11, 28, 6, 0));
    }

    @Test
    void semaineDuLundiAuDimanche() {
        assertThat(JourneeDeJeu.lundiDeLaSemaine(LocalDate.of(2026, 11, 29))).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(JourneeDeJeu.lundiDeLaSemaine(LocalDate.of(2026, 11, 23))).isEqualTo(LocalDate.of(2026, 11, 23));
    }

    private static Instant paris(int annee, int mois, int jour, int heure, int minute) {
        return LocalDateTime.of(annee, mois, jour, heure, minute).atZone(Fuseau.PARIS).toInstant();
    }
}
