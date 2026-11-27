package fr.tclrcc.bankroll.proposition.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ParseurLigneJournalTest {

    /** Ligne réelle du journal (A → AE), cf. PLAN.md lot 4. */
    private static final List<Object> LIGNE_GOJO = Arrays.asList(
            "11/11/2026", "Tennis", "ATP Stockholm", "Gojo - Humbert", "Gagne au moins 1 set", "Gojo", "1,54",
            "", "60,0%", "1,67", "-7,6%", "1,54", "0,0%", "P", "-", "", "8e de finale...", "15:57", "Dur indoor",
            "ATP 250", "11,2%", "59,9%", "", "-4,9%", "N", "", "", "", "Skill v1", "Vainqueur et sets", "8,4%");

    @Test
    void ligneReelleDuJournal() {
        LigneJournal ligne = ParseurLigneJournal.parser(LIGNE_GOJO, 42);

        assertThat(ligne).isInstanceOf(LigneJournal.Valide.class);
        PropositionLue p = ((LigneJournal.Valide) ligne).proposition();
        assertThat(p.date()).isEqualTo(LocalDate.of(2026, 11, 11));
        assertThat(p.sport()).isEqualTo("Tennis");
        assertThat(p.competition()).isEqualTo("ATP Stockholm");
        assertThat(p.match()).isEqualTo("Gojo - Humbert");
        assertThat(p.marche()).isEqualTo("Gagne au moins 1 set");
        assertThat(p.choix()).isEqualTo("Gojo");
        assertThat(p.cote()).isEqualTo(new BigDecimal("1.540"));
        assertThat(p.resultat()).isEqualTo(ResultatProposition.PERDU);
        assertThat(p.commentaire()).isEqualTo("8e de finale...");
        assertThat(p.surface()).isEqualTo("Dur indoor");
        assertThat(p.niveauCompetition()).isEqualTo("ATP 250");
        assertThat(p.statutProposition()).isNull();
        assertThat(p.niveauPari()).isNull();
        assertThat(p.versionSkill()).isEqualTo("Skill v1");
        assertThat(p.famille()).isEqualTo("Vainqueur et sets");
        assertThat(p.ligneSource()).isEqualTo(42);
    }

    @Test
    void ligneCourteLesCellulesManquantesSontVides() {
        LigneJournal ligne = ParseurLigneJournal.parser(List.of("12/11/2026", "Foot", "L1", "PSG - OM"), 3);

        PropositionLue p = ((LigneJournal.Valide) ligne).proposition();
        assertThat(p.cote()).isNull();
        assertThat(p.resultat()).isEqualTo(ResultatProposition.EN_ATTENTE);
        assertThat(p.famille()).isNull();
    }

    @Test
    void coteEnNombreBrut() {
        LigneJournal ligne = ParseurLigneJournal.parser(List.of("12/11/2026", "Foot", "L1", "PSG - OM", "1N2", "PSG",
                1.5), 3);

        assertThat(((LigneJournal.Valide) ligne).proposition().cote()).isEqualTo(new BigDecimal("1.500"));
    }

    @Test
    void ligneSansDateOuDateIllisibleIgnoree() {
        assertThat(ParseurLigneJournal.parser(Arrays.asList("", "Foot", "L1", "PSG - OM"), 5))
                .isEqualTo(new LigneJournal.Ignoree(5, "date absente"));
        assertThat(ParseurLigneJournal.parser(List.of("31/02/2026", "Foot", "L1", "PSG - OM"), 6))
                .isEqualTo(new LigneJournal.Ignoree(6, "date illisible : 31/02/2026"));
        assertThat(ParseurLigneJournal.parser(List.of(), 7)).isEqualTo(new LigneJournal.Ignoree(7, "date absente"));
    }

    @Test
    void valeursDeCellules() {
        assertThat(ValeursCellule.nombre("1 234,50")).contains(new BigDecimal("1234.50"));
        assertThat(ValeursCellule.nombre(" 2.10 ")).contains(new BigDecimal("2.10"));
        assertThat(ValeursCellule.nombre(3)).contains(new BigDecimal("3"));
        assertThat(ValeursCellule.nombre("-")).isEmpty();
        assertThat(ValeursCellule.nombre("abc")).isEmpty();
        assertThat(ValeursCellule.pourcentage(0.67)).contains(new BigDecimal("0.67"));
        assertThat(ValeursCellule.pourcentage("-7,6%")).contains(new BigDecimal("-0.076"));
        assertThat(ValeursCellule.date("1/2/2026")).contains(LocalDate.of(2026, 2, 1));
        assertThat(ValeursCellule.date(46337)).contains(LocalDate.of(2026, 11, 11));
        assertThat(ValeursCellule.texte("  Gojo ")).isEqualTo("Gojo");
    }
}
