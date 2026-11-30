package fr.tclrcc.bankroll.capture.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import fr.tclrcc.bankroll.capture.domaine.RapprochementJournal.Resultat;

class RapprochementJournalTest {

    private static final LocalDate JOUR = LocalDate.of(2026, 11, 30);

    /** Propositions réelles du journal du 30/11 (mêmes textes, identifiants locaux). */
    private static final List<PropositionCandidate> JOURNAL_30_11 = List.of(
            p(1, "Cagliari - Milan AC", "1ère mi-temps (seule) - Nombre total de buts", "Plus de 0,5"),
            p(2, "Cagliari - Milan AC", "Nombre total de buts (t. rég)", "Moins de 3,5"),
            p(3, "Cagliari - Milan AC", "Joueur décisif (buteur ou passeur décisif dans le t. rég)",
                    "Christian Pulisic"),
            p(4, "Espanyol - Getafe", "1ère mi-temps (seule) - Double chance & Les 2 équipes marquent",
                    "Espanyol / Nul & Non (Getafe ne marque pas en 1re MT)"),
            p(5, "Espanyol - Getafe", "Nombre total de buts (t. rég)", "Moins de 2,5"),
            p(6, "Espanyol - Getafe", "Résultat (remboursé si match nul)", "Espanyol"),
            p(7, "Espanyol - Getafe", "Mi-temps / Fin de match", "Nul / Espanyol"),
            p(8, "Casa Pia - Braga", "2ème mi-temps (seule) - Nombre total de buts - Sporting Braga",
                    "Plus de 0,5 (Braga marque en 2e MT)"),
            p(9, "Casa Pia - Braga", "Buteur (t. rég)", "Pau Víctor"),
            p(10, "Casa Pia - Braga", "Score Exact - Multichoix", "Score 0-1, 0-2 ou 0-3"));

    private static PropositionCandidate p(long id, String match, String marche, String choix) {
        return new PropositionCandidate(id, JOUR, match, marche, choix, "Principal", (int) id);
    }

    private static SelectionLue lue(String match, String marche, String choix) {
        return new SelectionLue(match, marche, choix, null, NormalisationTexte.remplacant(marche, choix), null,
                Map.of());
    }

    private static List<Resultat> rapprocher(List<PropositionCandidate> journal, SelectionLue... selections) {
        return RapprochementJournal.rapprocher(Arrays.asList(selections), journal, JOUR);
    }

    private static Long lien(List<PropositionCandidate> journal, SelectionLue selection) {
        PropositionCandidate liee = rapprocher(journal, selection).getFirst().proposition();
        return liee == null ? null : liee.id();
    }

    @Test
    @DisplayName("Cas 26 — Combiné du 30/11 : seul le score exact de Casa Pia - Braga est au journal")
    void combineDuTrenteNovembre() {
        List<Resultat> resultats = rapprocher(JOURNAL_30_11,
                lue("Cagliari - Milan AC", "Résultat du match (t. rég)", "Nul"),
                lue("Espanyol - Getafe", "Score Exact - Multichoix", "1 - 0, 2 - 0 ou 3 - 0"),
                lue("Benfica - Famalicao", "Joueur + son remplaçant décisif 2 fois ou + (t. rég)",
                        "Vangelis Pavlidis"),
                lue("Casa Pia Atletico - Sporting Braga", "Score Exact - Multichoix", "0 - 1, 0 - 2 ou 0 - 3"));

        assertThat(resultats).extracting(r -> r.proposition() == null ? null : r.proposition().id())
                .containsExactly(null, null, null, 10L);
        assertThat(resultats).extracting(r -> r.duMatch() == null ? null : r.duMatch().match())
                .containsExactly("Cagliari - Milan AC", "Espanyol - Getafe", null, "Casa Pia - Braga");
    }

    @Test
    @DisplayName("Cas 27 — Simple du 30/11 : « + de 0,5 » en 2e mi-temps pour Braga")
    void simpleDuTrenteNovembre() {
        assertThat(lien(JOURNAL_30_11, lue("Casa Pia Atletico - Sporting Braga",
                "2ème mi-temps (seule) - Nombre total de buts - Sporting Braga", "+ de 0,5"))).isEqualTo(8);
    }

    @DisplayName("Cas 27 — Le même pari est lié, un pari voisin ne l'est jamais")
    @ParameterizedTest(name = "{0} · {1} · {2} → {3}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            // Même pari, écrit autrement.
            "Cagliari - AC Milan|Nombre total de buts (t. rég)|- de 3,5|2",
            "Cagliarl - Milan AC|Nombre total de buts|Moins de 3,5 buts|2",
            "Cagliari - Milan AC|1ère mi-temps (seule) - Nombre total de buts|+ de 0,5|1",
            "Cagliari - Milan AC|Joueur décisif (t. rég)|C. Pulisic|3",
            "Cagliari - Milan AC|Joueur décisif (t. rég)|Pulisic|3",
            "Cagliari - Milan AC|Joueur + son remplaçant décisif (t. rég)|Christian Pulisic|3",
            "Espanyol Barcelone - Getafe CF|Résultat (remboursé si match nul)|Espanyol Barcelone|6",
            "Espanyol - Getafe|Mi-temps / Fin de match|Nul / Espanyol|7",
            "Casa Pia Atletico - Sporting Braga|Buteur (t. rég)|Pau Victor|9",
            "Casa Pia Atletico - Sporting Braga|Score Exact - Multichoix|0 - 3, 0 - 1 ou 0 - 2|10",
            // Pari voisin mais différent : jamais lié.
            "Casa Pia Atletico - Sporting Braga|2ème mi-temps (seule) - Nombre total de buts - Casa Pia Atletico|+ de 0,5|null",
            "Casa Pia Atletico - Sporting Braga|1ère mi-temps (seule) - Nombre total de buts - Sporting Braga|+ de 0,5|null",
            "Casa Pia Atletico - Sporting Braga|2ème mi-temps (seule) - Nombre total de buts|+ de 0,5|null",
            "Casa Pia Atletico - Sporting Braga|2ème mi-temps (seule) - Nombre total de buts - Sporting Braga|- de 0,5|null",
            "Casa Pia Atletico - Sporting Braga|2ème mi-temps (seule) - Nombre total de buts - Sporting Braga|+ de 1,5|null",
            "Casa Pia Atletico - Sporting Braga|Nombre total de buts - Sporting Braga|+ de 0,5|null",
            "Casa Pia Atletico - Sporting Braga|Score Exact - Multichoix|0 - 1, 0 - 2 ou 1 - 2|null",
            "Casa Pia Atletico - Sporting Braga|Score Exact - Multichoix|1 - 0, 2 - 0 ou 3 - 0|null",
            "Casa Pia Atletico - Sporting Braga|Buteur (t. rég)|Víctor Gómez|null",
            "Casa Pia Atletico - Sporting Braga|Buteur (t. rég)|João Victor|null",
            "Casa Pia Atletico - Sporting Braga|Joueur décisif (t. rég)|Pau Victor|null",
            "Cagliari - Milan AC|Joueur décisif 2 fois ou + (t. rég)|Christian Pulisic|null",
            "Cagliari - Milan AC|Joueur + son remplaçant décisif 2 fois ou + (t. rég)|Christian Pulisic|null",
            "Cagliari - Milan AC|Nombre total de buts (t. rég)|+ de 3,5|null",
            "Cagliari - Milan AC|Nombre total de buts - Milan AC|- de 3,5|null",
            "Espanyol - Getafe|Résultat du match (t. rég)|Espanyol|null",
            "Espanyol - Getafe|Résultat (remboursé si match nul)|Getafe|null",
            "Espanyol - Getafe|Mi-temps / Fin de match|Nul / Getafe|null",
            "Espanyol - Getafe|Mi-temps / Fin de match|Espanyol / Nul|null",
            // Autre match.
            "Milan AC - Cagliari|Nombre total de buts (t. rég)|- de 3,5|null",
            "Casa Pia (F) - Braga (F)|Buteur (t. rég)|Pau Victor|null",
            "Espanyol U19 - Getafe U19|Nombre total de buts (t. rég)|- de 2,5|null"})
    void lieLeMemePariEtLuiSeul(String match, String marche, String choix, Long attendu) {
        assertThat(lien(JOURNAL_30_11, lue(match, marche, choix))).isEqualTo(attendu);
    }

    @ParameterizedTest
    @CsvSource({
            "Casa Pia Atletico - Sporting Braga, Casa Pia - Braga, true",
            "Paris SG - Nice, PSG - Nice, true",
            "Paris Saint-Germain - AS Rome, PSG - Rome, true",
            "Paris FC - Nice, PSG - Nice, false",
            "Manchester City - Fulham, Man City - Fulham, true",
            "Manchester United - Fulham, Man City - Fulham, false",
            "Carlos Alcaraz - Ben Shelton, Alcaraz - Shelton, true",
            "Bodo/Glimt - LASK Linz, Bodø/Glimt - LASK, true",
            "Borussia Mönchengladbach - Dortmund, B. Monchengladbach - Dortmund, true",
            "Basaksehir - Corum, Başakşehir - Çorum, true",
            "Real Madrid - Betis, Atlético Madrid - Celta, false",
            "Lens - Brest, Lens - Lille, false",
            "Lens - Brest, Lens, false"})
    void reconnaitLeMatch(String betclic, String journal, boolean reconnu) {
        assertThat(SimilariteNoms.matchs(betclic, journal) >= SimilariteNoms.MATCH_MIN).isEqualTo(reconnu);
    }

    @Test
    void deuxMatchsTropProchesNeSontPasDepartages() {
        List<PropositionCandidate> journal = List.of(
                p(1, "Real Madrid - Betis", "Résultat", "Betis"), p(2, "Atlético Madrid - Betis", "Résultat", "Betis"));

        assertThat(rapprocher(journal, lue("Madrid - Betis", "Résultat", "Betis")))
                .containsExactly(new Resultat(null, null));
        assertThat(lien(journal, lue("Real Madrid - Betis", "Résultat du match", "Betis"))).isEqualTo(1);
    }

    @Test
    void deuxJoueursDuMemeNomNeSontPasDepartages() {
        List<PropositionCandidate> journal = List.of(p(1, "Inter - Lens", "Buteur", "L. Martinez"),
                p(2, "Inter - Lens", "Buteur", "J. Martinez"));

        assertThat(lien(journal, lue("Inter - Lens", "Buteur (t. rég)", "Martinez"))).isNull();
        assertThat(lien(journal, lue("Inter - Lens", "Buteur (t. rég)", "Lautaro Martinez"))).isEqualTo(1);
    }

    @Test
    void unMotCommunAuxDeuxEquipesNeDesignePersonne() {
        List<PropositionCandidate> journal = List.of(p(1, "Real Madrid - Atlético Madrid", "Résultat", "Real Madrid"));

        assertThat(lien(journal, lue("Real Madrid - Atletico Madrid", "Résultat", "Real Madrid"))).isEqualTo(1);
        assertThat(lien(journal, lue("Real Madrid - Atletico Madrid", "Résultat", "Atletico Madrid"))).isNull();
    }

    @Test
    void avecRemplacantAuJournalMaisPasSurLaCapture() {
        List<PropositionCandidate> journal = List.of(
                p(1, "Lecce - Atalanta", "Buteur (t. rég)", "Nikola Krstovic (ou son remplaçant)"));

        assertThat(lien(journal, lue("Lecce - Atalanta", "Buteur (t. rég)", "Nikola Krstovic"))).isNull();
        assertThat(lien(journal, lue("Lecce - Atalanta", "Joueur + son remplaçant buteur", "Nikola Krstovic")))
                .isEqualTo(1);
    }

    @Test
    void doublonsDuMemePari() {
        PropositionCandidate retiree = new PropositionCandidate(1, JOUR, "Lens - Brest", "Résultat", "Lens",
                "Retiré", 90);
        PropositionCandidate hier = new PropositionCandidate(2, JOUR.minusDays(1), "Lens - Brest", "Résultat", "Lens",
                "Principal", 80);
        PropositionCandidate v2 = new PropositionCandidate(3, JOUR, "Lens - Brest", "Résultat", "Lens", "Principal",
                10);
        PropositionCandidate v3 = new PropositionCandidate(4, JOUR, "Lens - Brest", "Résultat du match (t. rég)",
                "Lens", "Alternative", 11);
        SelectionLue lens = lue("Lens - Brest", "Résultat du match (t. rég)", "Lens");

        assertThat(lien(List.of(retiree, hier, v2, v3), lens)).as("ligne la plus récente").isEqualTo(4);
        assertThat(lien(List.of(retiree, hier, v2), lens)).as("date la plus proche").isEqualTo(3);
        assertThat(lien(List.of(retiree, hier), lens)).as("non retirée").isEqualTo(2);
        assertThat(lien(List.of(retiree), lens)).as("retirée, faute de mieux").isEqualTo(1);
    }

    @Test
    void unePropositionNEstLieeQuUneFois() {
        SelectionLue lens = lue("Lens - Brest", "Résultat", "Lens");

        assertThat(rapprocher(List.of(p(1, "Lens - Brest", "Résultat", "Lens")), lens, lens))
                .extracting(Resultat::proposition).extracting(c -> c == null ? null : c.id())
                .containsExactly(1L, null);
    }

    @Test
    void champsIllisiblesOuJournalVide() {
        assertThat(rapprocher(List.of(), lue("Lens - Brest", "Résultat", "Lens")))
                .containsExactly(new Resultat(null, null));
        assertThat(rapprocher(JOURNAL_30_11, lue(null, "Résultat", "Lens")))
                .containsExactly(new Resultat(null, null));
        assertThat(rapprocher(JOURNAL_30_11, lue("Cagliari - Milan AC", null, "Nul")).getFirst().proposition())
                .isNull();
    }
}
