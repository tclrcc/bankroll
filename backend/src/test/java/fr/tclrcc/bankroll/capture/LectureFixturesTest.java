package fr.tclrcc.bankroll.capture;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.capture.domaine.ControlesCapture;
import fr.tclrcc.bankroll.capture.domaine.SelectionLue;
import fr.tclrcc.bankroll.capture.domaine.TicketLu;
import fr.tclrcc.bankroll.capture.domaine.TypeTicketLu;

/**
 * Les captures réelles, lues par le vrai Tesseract (paquets {@code tesseract-ocr} et {@code tesseract-ocr-fra} requis :
 * sans eux, ces tests échouent, ils ne sont pas ignorés). Toutes les valeurs attendues sont vérifiées.
 */
class LectureFixturesTest {

    private final LecteurCapture lecteur = new LecteurCaptureTesseract(new CaptureProperties(
            List.of("choom", "-n", "1000", "--", "tesseract"), Duration.ofSeconds(10), Duration.ofSeconds(5)));

    @Test
    @DisplayName("Cas 23 — combine-4.png : toutes les valeurs, rien à vérifier")
    void combineDeQuatreSelections() throws IOException {
        TicketLu ticket = lire("combine-4.png");

        assertThat(ticket.type()).isEqualTo(TypeTicketLu.COMBINE);
        assertThat(ticket.nbAnnonce()).isEqualTo(4);
        assertThat(ticket.coteTotale()).isEqualTo(new BigDecimal("59.35"));
        assertThat(ticket.mise()).isEqualTo(new BigDecimal("0.25"));
        assertThat(ticket.gainsPossibles()).isEqualTo(new BigDecimal("14.84"));
        assertThat(ticket.plusieursTickets()).isFalse();
        assertThat(ticket.selections()).hasSize(4);
        verifier(ticket.selections().get(0), "Cagliari - Milan AC", "Résultat du match (t. rég)", "Nul", "3.65",
                false, null);
        verifier(ticket.selections().get(1), "Espanyol - Getafe", "Score Exact - Multichoix",
                "1 - 0, 2 - 0 ou 3 - 0", "3.10", false, null);
        verifier(ticket.selections().get(2), "Benfica - Famalicao",
                "Joueur + son remplaçant décisif 2 fois ou + (t. rég)", "Vangelis Pavlidis", "2.25", true, "Décisif");
        verifier(ticket.selections().get(3), "Casa Pia Atletico - Sporting Braga", "Score Exact - Multichoix",
                "0 - 1, 0 - 2 ou 0 - 3", "2.33", false, null);
        assertThat(ControlesCapture.controler(ticket)).isEmpty();
        sansDoute(ticket);
    }

    @Test
    @DisplayName("Cas 24 — simple-braga.png : toutes les valeurs, rien à vérifier")
    void simple() throws IOException {
        TicketLu ticket = lire("simple-braga.png");

        assertThat(ticket.type()).isEqualTo(TypeTicketLu.SIMPLE);
        assertThat(ticket.nbAnnonce()).isEqualTo(1);
        assertThat(ticket.coteTotale()).isEqualTo(new BigDecimal("1.40"));
        assertThat(ticket.mise()).isEqualTo(new BigDecimal("1.00"));
        assertThat(ticket.gainsPossibles()).isEqualTo(new BigDecimal("1.40"));
        assertThat(ticket.selections()).hasSize(1);
        verifier(ticket.selections().getFirst(), "Casa Pia Atletico - Sporting Braga",
                "2ème mi-temps (seule) - Nombre total de buts - Sporting Braga", "+ de 0,5", "1.40", false, null);
        assertThat(ControlesCapture.controler(ticket)).isEmpty();
        sansDoute(ticket);
    }

    private TicketLu lire(String fichier) throws IOException {
        try (InputStream flux = getClass().getResourceAsStream("/captures/" + fichier)) {
            BufferedImage image = ImageIO.read(flux);
            return lecteur.lire(image).orElseThrow();
        }
    }

    private static void verifier(SelectionLue s, String match, String marche, String choix, String cote,
            boolean remplacant, String famille) {
        assertThat(s.match()).isEqualTo(match);
        assertThat(s.marche()).isEqualTo(marche);
        assertThat(s.choix()).isEqualTo(choix);
        assertThat(s.cote()).isEqualTo(new BigDecimal(cote));
        assertThat(s.remplacant()).isEqualTo(remplacant);
        assertThat(s.famille()).isEqualTo(famille);
    }

    /** Rien à vérifier : la seconde passe et les contrôles lèvent les doutes de la première. */
    private static void sansDoute(TicketLu ticket) {
        assertThat(ticket.doutes()).isEqualTo(Map.of());
        assertThat(ticket.selections()).allSatisfy(s -> assertThat(s.doutes()).isEqualTo(Map.of()));
    }
}
