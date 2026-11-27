package fr.tclrcc.bankroll.importjournal.domaine;

import static fr.tclrcc.bankroll.importjournal.FixturesJournal.GOJO;
import static fr.tclrcc.bankroll.importjournal.FixturesJournal.ligne;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;

class AnalyseJournalTest {

    @Test
    void ligneReelleEstLueEtSaClePorteLeNumeroDeLigneDeSource() {
        AnalyseJournal analyse = AnalyseJournal.analyser(List.of(GOJO));

        assertThat(analyse.lues()).isEqualTo(1);
        assertThat(analyse.ignorees()).isEmpty();
        PropositionAvecCle p = analyse.propositions().getFirst();
        assertThat(p.cleStable()).hasSize(64);
        assertThat(p.proposition().ligneSource()).as("la plage commence à la ligne 2").isEqualTo(2);
        assertThat(p.proposition().date()).isEqualTo(LocalDate.of(2026, 11, 11));
        assertThat(p.proposition().cote()).isEqualByComparingTo(new BigDecimal("1.54"));
        assertThat(p.proposition().resultat()).isEqualTo(ResultatProposition.PERDU);
        assertThat(p.proposition().famille()).isEqualTo("Vainqueur et sets");
        assertThat(p.proposition().versionSkill()).isEqualTo("Skill v1");
    }

    @Test
    void lesColonnesNonListeesSontIgnoreesEtLeStatutEtLeNiveauSontRepris() {
        List<Object> l = ligne("12/11/2026", "Foot", "PSG - OM", "Résultat", "PSG", 1.9, "", "Grosse cote", "🚀",
                "Skill v3", "Résultat");
        l.set(7, "10");      // Mise (€) : ignorée
        l.set(23, "5,0%");   // Edge : ignorée

        PropositionAvecCle p = AnalyseJournal.analyser(List.of(l)).propositions().getFirst();

        assertThat(p.proposition().statutProposition()).isEqualTo("Grosse cote");
        assertThat(p.proposition().niveauPari()).isEqualTo("🚀");
        assertThat(p.proposition().cote()).isEqualByComparingTo("1.9");
        assertThat(p.proposition().resultat()).isEqualTo(ResultatProposition.EN_ATTENTE);
    }

    @Test
    void lignesIncompletesOuVidesSontIgnoreesAvecLeurRaison() {
        AnalyseJournal analyse = AnalyseJournal.analyser(List.of(
                GOJO,
                List.of(),                                                          // ligne 3 : vide
                Arrays.asList("", "Foot", "L1", "PSG - OM"),                         // ligne 4 : sans date
                Arrays.asList("12/11/2026", "Foot", "L1", ""),                       // ligne 5 : sans match
                Arrays.asList("pas une date", "Foot", "L1", "PSG - OM"),             // ligne 6 : date illisible
                Arrays.asList("", "", "", "")));                                     // ligne 7 : vide

        assertThat(analyse.lues()).isEqualTo(6);
        assertThat(analyse.propositions()).hasSize(1);
        assertThat(analyse.ignorees()).containsExactly(
                new IgnoreeImport(3, "ligne vide"),
                new IgnoreeImport(4, "date absente"),
                new IgnoreeImport(5, "match absent"),
                new IgnoreeImport(6, "date illisible : pas une date"),
                new IgnoreeImport(7, "ligne vide"));
        assertThat(analyse.lues()).isEqualTo(analyse.propositions().size() + analyse.ignorees().size());
    }

    @Test
    void cleStableIdentiqueApresTriEtSuffixePourLesDoublonsExacts() {
        List<Object> a = ligne("12/11/2026", "Foot", "PSG - OM", "Résultat", "PSG", 1.9, "", "Principal", "✅",
                "Skill v3", "Résultat");
        List<Object> b = ligne("12/11/2026", "Foot", "Lyon - Nice", "BTTS", "Oui", 1.8, "", "Alternative", "⚠️",
                "Skill v3", "Buts du match");
        List<Object> doublon = new ArrayList<>(a);

        AnalyseJournal avant = AnalyseJournal.analyser(List.of(a, b, doublon));
        AnalyseJournal apresTri = AnalyseJournal.analyser(List.of(b, doublon, a));

        assertThat(avant.propositions().stream().map(PropositionAvecCle::cleStable)).doesNotHaveDuplicates();
        assertThat(avant.propositions().stream().map(PropositionAvecCle::cleStable))
                .containsExactlyInAnyOrderElementsOf(apresTri.propositions().stream()
                        .map(PropositionAvecCle::cleStable).toList());
        assertThat(avant.propositions().get(2).cleStable()).isEqualTo(avant.propositions().get(0).cleStable() + "-2");
    }

    @Test
    void journalSansLigne() {
        AnalyseJournal analyse = AnalyseJournal.analyser(List.of());

        assertThat(analyse.lues()).isZero();
        assertThat(analyse.propositions()).isEmpty();
        assertThat(analyse.ignorees()).isEmpty();
    }
}
