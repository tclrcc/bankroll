package fr.tclrcc.bankroll.capture.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Parseur sur des textes OCR construits ou bruités, sans Tesseract. */
class ParseurTicketBetclicTest {

    private static final String MARCHE = "Résultat du match (t. rég)";

    private static TicketLu lire(CaptureFactice capture) {
        return ParseurTicketBetclic.lire(capture.lire()).orElseThrow();
    }

    private static CaptureFactice simple() {
        return CaptureFactice.ticket("Simple").pari("Nul", MARCHE, "3,65");
    }

    private static CaptureFactice finir(CaptureFactice capture) {
        return capture.pied(null, "1,00 €", "3,65 €");
    }

    @Test
    void litUnCombineEnDirectAvecMinuteEtButeurs() {
        TicketLu ticket = lire(CaptureFactice.ticket("Combiné (2)")
                .pari("Nul", MARCHE, "3,65")
                .centre("42' • MT 1").direct("Cagliari", "Milan AC").centre("A. Rabiot 8'")
                .pari("1-0,2-0Oou3-0", "Score Exact - Multichoix", "3,10")
                .centre("26' • MT 1").direct("Espanyol", "Getafe")
                .pied("11,32", "0,25 €", "2,83 €"));

        assertThat(ticket.type()).isEqualTo(TypeTicketLu.COMBINE);
        assertThat(ticket.nbAnnonce()).isEqualTo(2);
        assertThat(ticket.selections()).extracting(SelectionLue::match)
                .containsExactly("Cagliari - Milan AC", "Espanyol - Getafe");
        assertThat(ticket.selections()).extracting(SelectionLue::choix)
                .containsExactly("Nul", "1 - 0, 2 - 0 ou 3 - 0");
        assertThat(ticket.selections()).extracting(SelectionLue::cote)
                .containsExactly(new BigDecimal("3.65"), new BigDecimal("3.10"));
        assertThat(ticket.coteTotale()).isEqualTo(new BigDecimal("11.32"));
        assertThat(ticket.mise()).isEqualTo(new BigDecimal("0.25"));
        assertThat(ticket.gainsPossibles()).isEqualTo(new BigDecimal("2.83"));
        assertThat(ticket.doutes()).isEmpty();
        assertThat(ticket.selections()).allSatisfy(s -> assertThat(s.doutes()).isEmpty());
    }

    // ---- Encadré du match ----

    @ParameterizedTest
    @DisplayName("Cas 25 — Encadré avec score, ou d'avant-match (tiret, heure, date)")
    @ValueSource(strings = {
            "Casa Pia 0 - 1 Braga",
            "Casa Pia 0-1 Braga",
            "Casa Pia [0 - 1] Braga",
            "Casa Pia (0-0. Braga",
            "Casa Pia - Braga",
            "Casa Pia – Braga",
            "Casa Pia 20:45 Braga",
            "Casa Pia 20h45 Braga",
            "Casa Pia 30/11 20:45 Braga",
            "Casa Pia 30/11/2026 à 20:45 Braga",
            "Casa Pia lun. 30 nov. 20:45 Braga",
            "Casa Pia Auj. 20:45 Braga",
            "Casa Pia Aujourd'hui 20h45 Braga",
            "Casa Pia Demain Braga",
            "Casa Pia Demain à 18:00 Braga",
            "Casa Pia - Braga 20:45",
            "20:45 Casa Pia - Braga",
            "Aujourd'hui 20:45 Casa Pia - Braga"})
    void accepteLesDeuxFormatsDEncadre(String encadre) {
        SelectionLue selection = lire(finir(simple().centre(encadre))).selections().getFirst();

        assertThat(selection.match()).isEqualTo("Casa Pia - Braga");
        assertThat(selection.doutes()).doesNotContainKey(Champ.MATCH);
    }

    @ParameterizedTest
    @DisplayName("Date ou heure seule, au-dessus ou en dessous du match : ignorée")
    @ValueSource(strings = {"20:45", "Aujourd'hui 20:45", "lun. 30 nov. - 20:45", "30/11 à 20h45", "Demain"})
    void ignoreLaDateSurUneLigneAPart(String date) {
        assertThat(lire(finir(simple().centre(date).direct("Casa Pia", "Braga"))).selections())
                .extracting(SelectionLue::match).containsExactly("Casa Pia - Braga");
        assertThat(lire(finir(simple().centre("Casa Pia - Braga").centre(date))).selections())
                .extracting(SelectionLue::match).containsExactly("Casa Pia - Braga");
    }

    @Test
    void uneHeureEntreDeuxNomsEcartesEstUneSeparation() {
        // Heure à la place de la pastille : trois groupes séparés par de grands espaces.
        assertThat(lire(finir(simple().centre("Casa Pia       20:45       Braga"))).selections())
                .extracting(SelectionLue::match).containsExactly("Casa Pia - Braga");
    }

    @ParameterizedTest
    @CsvSource({
            "Paris-SG - Saint-Étienne, Paris-SG - Saint-Étienne",
            "Paris-SG 0 - 1 Saint-Étienne, Paris-SG - Saint-Étienne",
            "Nice 0 - 1 Marseille, Nice - Marseille",
            "Lens 2 - 0 Mainz, Lens - Mainz",
            "Marseille 20:45 Le Mans, Marseille - Le Mans",
            "Schalke 04 2 - 0 Mainz 05, Schalke 04 - Mainz 05",
            "Schalke 04 - Mainz 05, Schalke 04 - Mainz 05",
            "Hannover 96 - 1860 Munich, Hannover 96 - 1860 Munich",
            "Martigues - Samsunspor, Martigues - Samsunspor"})
    void neCoupePasLesNomsDeClubs(String encadre, String attendu) {
        assertThat(lire(finir(simple().centre(encadre))).selections())
                .extracting(SelectionLue::match).containsExactly(attendu);
    }

    @Test
    void scoreMalLuEntreLesEquipesEstAVerifier() {
        SelectionLue selection = lire(finir(simple().centre("Cagliari (ED Milan AC"))).selections().getFirst();

        assertThat(selection.match()).isEqualTo("Cagliari - Milan AC");
        assertThat(selection.doutes()).containsEntry(Champ.MATCH, Doute.STRUCTURE);
    }

    @Test
    void desButeursDesDeuxCotesNeSontPasUnMatch() {
        assertThat(lire(finir(simple().direct("Cagliari", "Milan AC").direct("G. Borrelli 12'", "A. Rabiot 8'")))
                .selections()).extracting(SelectionLue::match).containsExactly("Cagliari - Milan AC");

        SelectionLue illisible = lire(finir(simple().direct("G. Borrelli 12'", "A. Rabiot 8'")))
                .selections().getFirst();
        assertThat(illisible.match()).isNull();
        assertThat(illisible.doutes()).containsEntry(Champ.MATCH, Doute.ABSENT);
    }

    // ---- Textes et nombres bruités ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Résuitat du match (L rég)|Résultat du match (t. rég)",
            "Résultat du match (+ rég)|Résultat du match (t. rég)",
            "Résultat du match (t.rég)|Résultat du match (t. rég)",
            "® $core Exact - Mutichoix|Score Exact - Multichoix",
            "Nombre total de buts - Sporting Braga|Nombre total de buts - Sporting Braga",
            "Nombre de buts - Marsala|Nombre de buts - Marsala"})
    void corrigeLeVocabulaireDuMarche(String lu, String attendu) {
        TicketLu ticket = lire(finir(CaptureFactice.ticket("Simple").pari("Nul", lu, "3,65").direct("Aaa", "Bbb")));

        assertThat(ticket.selections().getFirst().marche()).isEqualTo(attendu);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "+de 0,5|+ de 0,5",
            "+ de 0,5|+ de 0,5",
            "-de 2,5|- de 2,5",
            "1-0,2-0ou3-0|1 - 0, 2 - 0 ou 3 - 0",
            "0 - 1, 0 - 2 ou 0 - 3|0 - 1, 0 - 2 ou 0 - 3",
            "1-O|1 - 0",
            "Joeur Exat|Joeur Exat",
            "Espanyol / Nul & Non|Espanyol / Nul & Non"})
    void remetLeChoixEnForme(String lu, String attendu) {
        TicketLu ticket = lire(finir(CaptureFactice.ticket("Simple").pari(lu, MARCHE, "3,65").direct("Aaa", "Bbb")));

        assertThat(ticket.selections().getFirst().choix()).isEqualTo(attendu);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "3,65|3.65|", "3.65|3.65|", "3, 65|3.65|", "365|3.65|REPARATION", "1O5|1.05|REPARATION",
            "12,5O|12.50|REPARATION", "1250|12.50|REPARATION"})
    void repareLesCotes(String lue, String attendue, Doute doute) {
        SelectionLue selection = lire(
                finir(CaptureFactice.ticket("Simple").pari("Nul", MARCHE, lue).direct("Aaa", "Bbb")))
                .selections().getFirst();

        assertThat(selection.cote()).isEqualTo(new BigDecimal(attendue));
        assertThat(selection.doutes().get(Champ.COTE)).isEqualTo(doute);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1,00", "0,95", "abc", "SOS", "3"})
    void refuseUneCoteImpossible(String lue) {
        SelectionLue selection = lire(
                finir(CaptureFactice.ticket("Simple").pari("Nul", MARCHE, lue).direct("Aaa", "Bbb")))
                .selections().getFirst();

        assertThat(selection.cote()).isNull();
        assertThat(selection.doutes()).containsEntry(Champ.COTE, Doute.ABSENT);
    }

    @Test
    void signaleUnTexteLuAvecPeuDeConfiance() {
        SelectionLue selection = lire(finir(CaptureFactice.ticket("Simple")
                .pari("Nikola Krstovic", "Buteur (t. rég)", "1,83", ParseurTicketBetclic.CONFIANCE_MIN - 1)
                .direct("Lecce", "Atalanta"))).selections().getFirst();

        assertThat(selection.doutes()).containsOnlyKeys(Champ.CHOIX).containsEntry(Champ.CHOIX, Doute.CONFIANCE);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Vangelis Pavlidis|Joueur + son remplaçant décisif 2 fois ou + (t. rég)|Vangelis Pavlidis|true|Décisif",
            "Krstovic (ou son remplaçant)|Buteur (t. rég)|Krstovic|true|Buteur",
            "Krstovic + son remplacant|Buteur (t. rég)|Krstovic|true|Buteur",
            "Pavlidis|Joueur + son rempiaçant buteur|Pavlidis|true|Buteur",
            "Pavlidis|Joueur décisif (buteur ou passeur décisif dans le t. rég)|Pavlidis|false|Décisif",
            "Pavlidis & Benfica|Buteur & Résultat|Pavlidis & Benfica|false|null",
            "Nul|Résultat du match|Nul|false|null"})
    void detecteLeRemplacantEtLaFamille(String choixLu, String marche, String choix, boolean remplacant,
            String famille) {
        SelectionLue selection = lire(
                finir(CaptureFactice.ticket("Simple").pari(choixLu, marche, "2,25").direct("Aaa", "Bbb")))
                .selections().getFirst();

        assertThat(selection.choix()).isEqualTo(choix);
        assertThat(selection.remplacant()).isEqualTo(remplacant);
        assertThat(selection.famille()).isEqualTo(famille);
    }

    // ---- Structure du ticket ----

    @Test
    void troisLignesDeTexteSontAVerifier() {
        SelectionLue selection = lire(finir(CaptureFactice.ticket("Simple")
                .pari("Espanyol ou nul", "Double chance & nombre total", "1,83").suite("de buts (t. rég)")
                .direct("Espanyol", "Getafe"))).selections().getFirst();

        assertThat(selection.choix()).isEqualTo("Espanyol ou nul");
        assertThat(selection.marche()).isEqualTo("Double chance & nombre total de buts (t. rég)");
        assertThat(selection.match()).isEqualTo("Espanyol - Getafe");
        assertThat(selection.doutes()).containsEntry(Champ.CHOIX, Doute.STRUCTURE)
                .containsEntry(Champ.MARCHE, Doute.STRUCTURE);
    }

    @Test
    void uneCoteOuUnMatchIllisibleNeFaitPasPerdreLaSelection() {
        TicketLu ticket = lire(CaptureFactice.ticket("Combiné (3)")
                .pari("Nul", MARCHE, null).direct("Cagliari", "Milan AC")
                .pari("Lens", MARCHE, "2,10").centre("???")
                .pari("Lyon", null, "1,50").direct("Lyon", "Nice")
                .pied("11,50", "1,00 €", "11,50 €"));

        assertThat(ticket.selections()).hasSize(3);
        assertThat(ticket.selections().get(0).doutes()).containsOnlyKeys(Champ.COTE);
        assertThat(ticket.selections().get(1).doutes()).containsOnlyKeys(Champ.MATCH);
        assertThat(ticket.selections().get(2).doutes()).containsOnlyKeys(Champ.MARCHE);
        assertThat(ticket.selections()).allSatisfy(s -> assertThat(s.doutes()).containsValue(Doute.ABSENT));
    }

    @Test
    void lesMontantsAbsentsOuIllisiblesSontSignales() {
        TicketLu coupe = lire(CaptureFactice.ticket("Combiné (2)")
                .pari("Nul", MARCHE, "3,65").direct("Cagliari", "Milan AC")
                .pari("Lens", MARCHE, "2,10").direct("Lens", "Brest"));
        assertThat(coupe.selections()).hasSize(2);
        assertThat(coupe.coteTotale()).isNull();
        assertThat(coupe.mise()).isNull();
        assertThat(coupe.doutes()).containsOnlyKeys(Champ.COTE_TOTALE, Champ.MISE, Champ.GAINS_POSSIBLES)
                .containsValue(Doute.ABSENT);

        TicketLu illisible = lire(simple().direct("Aaa", "Bbb").pied(null, "€€", "365 €"));
        assertThat(illisible.mise()).isNull();
        assertThat(illisible.gainsPossibles()).isEqualTo(new BigDecimal("3.65"));
        assertThat(illisible.doutes()).containsEntry(Champ.MISE, Doute.ABSENT)
                .containsEntry(Champ.GAINS_POSSIBLES, Doute.REPARATION);
        assertThat(illisible.coteTotale()).as("simple : cote de la sélection").isEqualTo(new BigDecimal("3.65"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Combiné (4)|COMBINE|4", "Combine (4)|COMBINE|4", "Combiné(4)|COMBINE|4", "Cornbiné (4)|null|null",
            "Combiné|COMBINE|null", "Simple ..|SIMPLE|1", "Simpie|SIMPLE|1"})
    void litLEnTeteAUneFautePres(String entete, TypeTicketLu type, Integer annonce) {
        TicketLu ticket = lire(finir(CaptureFactice.ticket(entete).pari("Nul", MARCHE, "3,65").direct("Aaa", "Bbb")));

        if (type == null) {
            // En-tête illisible : le type vient du nombre de sélections, sans nombre annoncé.
            assertThat(ticket.type()).isEqualTo(TypeTicketLu.SIMPLE);
        } else {
            assertThat(ticket.type()).isEqualTo(type);
        }
        assertThat(ticket.nbAnnonce()).isEqualTo(annonce);
    }

    @Test
    void seulLePremierTicketEstLu() {
        TicketLu ticket = lire(finir(simple().direct("Cagliari", "Milan AC")).texteAGauche("Simple")
                .pari("Lens", MARCHE, "2,10").direct("Lens", "Brest").pied(null, "5,00 €", "10,50 €"));

        assertThat(ticket.plusieursTickets()).isTrue();
        assertThat(ticket.selections()).extracting(SelectionLue::choix).containsExactly("Nul");
        assertThat(ticket.mise()).isEqualTo(new BigDecimal("1.00"));
    }

    @Test
    void ignoreCeQuiEntoureLeTicketEtNeDependPasDesMarges() {
        TicketLu ticket = lire(finir(CaptureFactice.sansEntete().texteAGauche("Mes paris").texteAGauche("Simple")
                .pari("Nul", MARCHE, "3,65").direct("Cagliari", "Milan AC"))
                .texteAGauche("Partager ce pari").decaler(700));

        assertThat(ticket.type()).isEqualTo(TypeTicketLu.SIMPLE);
        assertThat(ticket.selections()).hasSize(1);
        assertThat(ticket.selections().getFirst().choix()).isEqualTo("Nul");
        assertThat(ticket.selections().getFirst().doutes()).isEmpty();
        assertThat(ticket.gainsPossibles()).isEqualTo(new BigDecimal("3.65"));
    }

    @Test
    void sansTicketLisibleNeRendRien() {
        assertThat(ParseurTicketBetclic.lire(List.of())).isEmpty();
        assertThat(ParseurTicketBetclic.lire(CaptureFactice.sansEntete().texteAGauche("Recette de cuisine")
                .centre("200 g de farine").lire())).isEmpty();
        // Une page qui ressemble à un ticket (l'écran de l'appli, par exemple), sans en-tête ni libellé Betclic.
        assertThat(ParseurTicketBetclic.lire(CaptureFactice.sansEntete()
                .pari("Nouveau ticket 1/2", "Journal synchronisé", "1,54")
                .direct("Coller une capture", "Choisir une image").lire())).isEmpty();
    }
}
