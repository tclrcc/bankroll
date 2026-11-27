package fr.tclrcc.bankroll.importjournal.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

class FenetreHoraireTest {

    private final FenetreHoraire dixAUne = new FenetreHoraire(LocalTime.of(10, 0), LocalTime.of(1, 0));

    @Test
    void fenetreQuiPasseMinuit() {
        assertThat(dixAUne.contient(LocalTime.of(10, 0))).isTrue();
        assertThat(dixAUne.contient(LocalTime.of(15, 30))).isTrue();
        assertThat(dixAUne.contient(LocalTime.of(23, 30))).isTrue();
        assertThat(dixAUne.contient(LocalTime.of(0, 0))).isTrue();
        assertThat(dixAUne.contient(LocalTime.of(0, 30))).isTrue();
        assertThat(dixAUne.contient(LocalTime.of(1, 0))).as("borne de fin incluse").isTrue();
    }

    @Test
    void horsFenetre() {
        assertThat(dixAUne.contient(LocalTime.of(1, 30))).isFalse();
        assertThat(dixAUne.contient(LocalTime.of(5, 0))).isFalse();
        assertThat(dixAUne.contient(LocalTime.of(9, 30))).isFalse();
    }

    @Test
    void fenetreDansLaJourneeEtJourneeEntiere() {
        FenetreHoraire matin = new FenetreHoraire(LocalTime.of(8, 0), LocalTime.of(12, 0));
        assertThat(matin.contient(LocalTime.of(8, 0))).isTrue();
        assertThat(matin.contient(LocalTime.of(12, 0))).isTrue();
        assertThat(matin.contient(LocalTime.of(12, 30))).isFalse();
        assertThat(matin.contient(LocalTime.of(7, 59))).isFalse();

        FenetreHoraire toute = new FenetreHoraire(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT);
        assertThat(toute.contient(LocalTime.of(3, 17))).isTrue();
    }
}
