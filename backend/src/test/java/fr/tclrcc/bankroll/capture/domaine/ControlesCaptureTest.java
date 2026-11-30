package fr.tclrcc.bankroll.capture.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import fr.tclrcc.bankroll.capture.domaine.Avertissement.Type;

/** Contrôles non bloquants et mise d'accord de deux lectures (SPEC §13). */
class ControlesCaptureTest {

    private static BigDecimal n(String valeur) {
        return valeur == null ? null : new BigDecimal(valeur);
    }

    private static SelectionLue selection(String choix, String cote, Map<Champ, Doute> doutes) {
        return new SelectionLue("A - B", "Résultat", choix, n(cote), false, null, doutes);
    }

    private static TicketLu combine(String total, String mise, String gains, Map<Champ, Doute> doutes,
            SelectionLue... selections) {
        return new TicketLu(TypeTicketLu.COMBINE, 2, List.of(selections), n(total), n(mise), n(gains), doutes, false);
    }

    private static TicketLu combine(String total, String mise, String gains, String... cotes) {
        return combine(total, mise, gains, Map.of(),
                Arrays.stream(cotes).map(c -> selection("X", c, Map.of())).toArray(SelectionLue[]::new));
    }

    private static List<Type> types(TicketLu ticket) {
        return ControlesCapture.controler(ticket).stream().map(Avertissement::type).toList();
    }

    @ParameterizedTest
    @CsvSource({
            // Seuil : 2 % de la cote totale lue (100,00), soit 2,00 inclus. Produit = 2,00 × la seconde cote.
            "50.00, false", "49.00, false", "48.99, true", "51.00, false", "51.01, true"})
    @DisplayName("Cas 28 — Cote totale à plus de 2 % du produit")
    void coteTotaleAPlusDeDeuxPourCentDuProduit(String secondeCote, boolean averti) {
        assertThat(types(combine("100.00", null, null, "2.00", secondeCote)))
                .isEqualTo(averti ? List.of(Type.ECART_COTE_TOTALE) : List.of());
    }

    @Test
    void donneLaValeurLueEtLaValeurCalculee() {
        assertThat(ControlesCapture.controler(combine("6.60", "1.00", "6.60", "2.00", "3.00")))
                .containsExactly(new Avertissement(Type.ECART_COTE_TOTALE, n("6.60"), n("6.00")));
        assertThat(ControlesCapture.controler(combine("6.00", "1.00", "6.60", "2.00", "3.00")))
                .containsExactly(new Avertissement(Type.ECART_GAINS, n("6.60"), n("6.00")));
    }

    @ParameterizedTest
    @CsvSource({
            "0.25, 59.35, 14.84, false",
            "10.00, 6.00, 61.22, false",
            "10.00, 6.00, 61.23, true",
            // 0,10 € × 1,05 = 0,105 € : l'arrondi (0,11 €) dépasse 2 %, mais pas un centime.
            "0.10, 1.05, 0.11, false",
            "0.10, 1.05, 0.12, true"})
    @DisplayName("Cas 28 — Gains à plus de 2 % et plus d'un centime")
    void gainsAPlusDeDeuxPourCentEtPlusDUnCentime(String mise, String cote, String gains, boolean averti) {
        TicketLu simple = new TicketLu(TypeTicketLu.SIMPLE, 1, List.of(selection("X", cote, Map.of())), n(cote),
                n(mise), n(gains), Map.of(), false);

        assertThat(types(simple)).isEqualTo(averti ? List.of(Type.ECART_GAINS) : List.of());
    }

    @Test
    void sansValeurPasDeControle() {
        assertThat(types(combine(null, "1.00", "6.00", "2.00", "3.00"))).isEmpty();
        assertThat(types(combine("6.00", null, "6.00", "2.00", "3.00"))).isEmpty();
        assertThat(types(combine("6.00", "1.00", null, "2.00", "3.00"))).isEmpty();
        assertThat(types(combine("60.00", null, null, "2.00", null))).isEmpty();
    }

    @Test
    void signaleLeNombreDeSelectionsEtLesAutresTickets() {
        TicketLu ticket = new TicketLu(TypeTicketLu.COMBINE, 3, combine("6.00", null, null, "2.00", "3.00")
                .selections(), n("6.00"), null, null, Map.of(), true);

        assertThat(ControlesCapture.controler(ticket)).containsExactly(
                new Avertissement(Type.PLUSIEURS_TICKETS, null, null),
                new Avertissement(Type.NB_SELECTIONS, n("2"), n("3")));
    }

    // ---- Doutes levés ou ajoutés ----

    @Test
    void unNombreRepareEstConfirmeParLesControles() {
        TicketLu ticket = combine("6.00", "1.00", "6.00", Map.of(Champ.MISE, Doute.REPARATION),
                selection("X", "2.00", Map.of(Champ.COTE, Doute.REPARATION, Champ.CHOIX, Doute.CONFIANCE)),
                selection("Y", "3.00", Map.of()));

        TicketLu confirme = ConsolidationLectures.confirmerParControles(ticket);

        assertThat(confirme.doutes()).isEmpty();
        assertThat(confirme.selections().getFirst().doutes())
                .as("un contrôle de cote ne dit rien du choix")
                .containsExactly(Map.entry(Champ.CHOIX, Doute.CONFIANCE));
    }

    @Test
    void unNombreRepareResteAVerifierSiLeControleEchoueOuManque() {
        SelectionLue reparee = selection("X", "2.00", Map.of(Champ.COTE, Doute.REPARATION));
        SelectionLue autre = selection("Y", "3.00", Map.of());

        for (String total : new String[] {"9.00", null}) {
            assertThat(ConsolidationLectures.confirmerParControles(combine(total, null, null, Map.of(), reparee, autre))
                    .selections().getFirst().doutes()).containsEntry(Champ.COTE, Doute.REPARATION);
        }
    }

    @Test
    void deuxLecturesIdentiquesLeventUnDouteDeConfianceSeulement() {
        TicketLu premiere = combine("6.00", "1.00", "6.00", Map.of(),
                selection("X", "2.00", Map.of(Champ.CHOIX, Doute.CONFIANCE, Champ.MARCHE, Doute.STRUCTURE)),
                selection("Y", "3.00", Map.of()));
        TicketLu seconde = combine("6.00", "1.00", "6.00", Map.of(),
                selection("X", "2.00", Map.of(Champ.MARCHE, Doute.STRUCTURE, Champ.MATCH, Doute.STRUCTURE)),
                selection("Y", "3.00", Map.of(Champ.MATCH, Doute.CONFIANCE)));

        TicketLu ticket = ConsolidationLectures.consolider(premiere, seconde);

        assertThat(ticket.selections().getFirst().doutes())
                .containsExactly(Map.entry(Champ.MARCHE, Doute.STRUCTURE));
    }

    @Test
    void deuxLecturesDifferentesSignalentLeChamp() {
        TicketLu premiere = combine("6.00", "1.00", "6.00", Map.of(),
                selection("Pavlidis", "2.00", Map.of()), selection("Y", "3.00", Map.of()));
        TicketLu seconde = combine("6.00", "1.00", "6.00", Map.of(),
                selection("Paviidis", "2.00", Map.of(Champ.CHOIX, Doute.CONFIANCE)), selection("Y", "3.00", Map.of()));

        TicketLu ticket = ConsolidationLectures.consolider(premiere, seconde);

        assertThat(ticket.selections().getFirst().choix()).isEqualTo("Pavlidis");
        assertThat(ticket.selections().getFirst().doutes()).containsEntry(Champ.CHOIX, Doute.CONFIANCE);
    }

    @Test
    void gardeLaLectureLaPlusCompletePuisCelleDontLesControlesPassent() {
        TicketLu complete = combine("6.00", "1.00", "6.00", "2.00", "3.00");
        TicketLu incomplete = combine("6.00", "1.00", "6.00", "2.00");
        TicketLu incoherente = combine("9.00", "1.00", "6.00", "2.00", "3.00");

        assertThat(ConsolidationLectures.consolider(incomplete, complete)).isEqualTo(complete);
        assertThat(ConsolidationLectures.consolider(incoherente, complete).coteTotale()).isEqualByComparingTo("6.00");
        assertThat(ConsolidationLectures.consolider(null, complete)).isEqualTo(complete);
        assertThat(ConsolidationLectures.consolider(incomplete, null)).isEqualTo(incomplete);
        assertThat(ConsolidationLectures.consolider(null, null)).isNull();
        assertThat(ConsolidationLectures.estSure(complete)).isTrue();
        assertThat(ConsolidationLectures.estSure(incomplete)).isFalse();
        assertThat(ConsolidationLectures.estSure(incoherente)).isFalse();
        assertThat(ConsolidationLectures.estSure(null)).isFalse();
    }
}
