package fr.tclrcc.bankroll.capture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import fr.tclrcc.bankroll.AbstractApiIT;

/** {@code POST /api/captures/lecture} : lecture réelle (Tesseract), rapprochement en base, refus. */
class CaptureApiIT extends AbstractApiIT {

    private static final String LECTURE = "/captures/lecture";
    /** 30/11/2026 à 21:30, heure de Paris. */
    private static final Instant SOIREE = Instant.parse("2026-11-30T20:30:00Z");

    @MockitoSpyBean
    private LecteurCapture lecteur;
    @MockitoSpyBean
    private Clock horloge;

    @BeforeEach
    void soireeDuTrenteNovembre() {
        doReturn(SOIREE).when(horloge).instant();
    }

    @Test
    void litLeCombineEtLieLaPropositionDuJournal() throws IOException {
        configurer();
        proposition("2026-11-30", "Football", "Cagliari - Milan AC", "Nombre total de buts (t. rég)", "Moins de 3,5",
                "1.28", 2);
        proposition("2026-11-30", "Football", "Espanyol - Getafe", "Résultat (remboursé si match nul)", "Espanyol",
                "1.40", 3);
        long scores = proposition("2026-11-30", "Football", "Casa Pia - Braga", "Score Exact - Multichoix",
                "Score 0-1, 0-2 ou 0-3", "2.37", 4);

        Rep r = postOctets(LECTURE, "image/png", fixture("combine-4.png")).attendu(200);

        assertThat(r.texte("$.type")).isEqualTo("COMBINE");
        assertThat(r.<Integer>lire("$.nbAnnonce")).isEqualTo(4);
        assertThat(r.montant("$.coteTotale")).isEqualByComparingTo("59.35");
        assertThat(r.montant("$.mise")).isEqualByComparingTo("0.25");
        assertThat(r.montant("$.gainsPossibles")).isEqualByComparingTo("14.84");
        assertThat(r.<List<Object>>lire("$.avertissements")).isEmpty();
        assertThat(r.<List<Object>>lire("$.aVerifier")).isEmpty();
        assertThat(r.<List<Integer>>lire("$.selections[*].propositionId"))
                .containsExactly(null, null, null, (int) scores);
        assertThat(r.<List<Boolean>>lire("$.selections[*].remplacant")).containsExactly(false, false, true, false);
        assertThat(r.texte("$.selections[2].famille")).isEqualTo("Décisif");
        assertThat(r.<Object>lire("$.selections[2].matchJournal")).isNull();
        assertThat(r.texte("$.selections[0].matchJournal.match")).isEqualTo("Cagliari - Milan AC");
        assertThat(r.texte("$.selections[3].match")).isEqualTo("Casa Pia Atletico - Sporting Braga");
        assertThat(r.texte("$.selections[3].matchJournal.match")).isEqualTo("Casa Pia - Braga");
        assertThat(r.texte("$.selections[3].matchJournal.date")).isEqualTo("2026-11-30");
        assertThat(r.texte("$.selections[3].matchJournal.sport")).isEqualTo("Football");

        // Le ticket pré-rempli s'enregistre tel quel : cote lue = cote prise, cote du journal conservée, MIXTE.
        Rep ticket = post("/tickets", """
                {"categorieId": %d, "mise": 0.25, "coteFinale": 59.35, "selections": [
                  {"match": "Benfica - Famalicao", "marche": "Joueur + son remplaçant décisif 2 fois ou + (t. rég)",
                   "choix": "Vangelis Pavlidis", "cote": 2.25, "remplacant": true, "famille": "Décisif"},
                  {"propositionId": %d, "cote": 2.33}]}""".formatted(idCategorie("Fun"), scores)).attendu(201);
        assertThat(ticket.texte("$.ticket.origine")).isEqualTo("MIXTE");
        assertThat(ticket.texte("$.ticket.selections[0].choix")).isEqualTo("Vangelis Pavlidis (ou son remplaçant)");
        assertThat(ticket.texte("$.ticket.selections[0].famille")).isEqualTo("Décisif");
        assertThat(ticket.montant("$.ticket.selections[1].cote")).isEqualByComparingTo("2.33");
        assertThat(ticket.montant("$.ticket.selections[1].coteProposee")).isEqualByComparingTo("2.37");
    }

    @Test
    void chercheDansLaJourneeDeJeuPlusOuMoinsUnJour() throws IOException {
        String marche = "2ème mi-temps (seule) - Nombre total de buts - Sporting Braga";
        proposition("2026-11-28", "Football", "Casa Pia - Braga", marche, "Plus de 0,5", "1.41", 2);
        assertThat(lireSimple().<Object>lire("$.selections[0].propositionId")).isNull();

        long demain = proposition("2026-12-01", "Football", "Casa Pia - Braga", marche, "Plus de 0,5", "1.41", 3);
        assertThat(lireSimple().<Integer>lire("$.selections[0].propositionId")).isEqualTo((int) demain);

        // 00:40 le 1er décembre : toujours la journée de jeu du 30, la veille (29/11) reste dans la fenêtre.
        retirerDuJournal(demain);
        doReturn(Instant.parse("2026-11-30T23:40:00Z")).when(horloge).instant();
        long hier = proposition("2026-11-29", "Football", "Casa Pia - Braga", marche, "Plus de 0,5", "1.41", 4);
        assertThat(lireSimple().<Integer>lire("$.selections[0].propositionId")).isEqualTo((int) hier);
    }

    @Test
    void accepteLeJpeg() throws IOException {
        BufferedImage png = ImageIO.read(getClass().getResourceAsStream("/captures/simple-braga.png"));
        BufferedImage rgb = new BufferedImage(png.getWidth(), png.getHeight(), BufferedImage.TYPE_INT_RGB);
        rgb.createGraphics().drawImage(png, 0, 0, null);

        Rep r = postOctets(LECTURE, "image/jpeg", encoder(rgb, "jpg")).attendu(200);

        assertThat(r.texte("$.selections[0].choix")).isEqualTo("+ de 0,5");
        assertThat(r.montant("$.selections[0].cote")).isEqualByComparingTo("1.40");
    }

    @Test
    void exigeLaSessionEtLeJetonCsrf() throws IOException {
        byte[] image = fixture("simple-braga.png");

        assertThat(client("10.9.9.8").sendBytes("POST", BASE + LECTURE, "image/png", image, Map.of()).statusCode())
                .isEqualTo(401);
        postOctetsSansCsrf(LECTURE, "image/png", image).problem(403);
        verify(lecteur, never()).lire(any());
    }

    @Test
    void refuseUneImageDePlusDeCinqMo() {
        Rep r = postOctets(LECTURE, "image/png", new byte[CaptureController.TAILLE_MAX + 1]).problem(413);

        assertThat(r.texte("$.type")).isEqualTo("image-trop-lourde");
        // Juste à la limite : la taille passe, c'est le contenu qui est refusé.
        postOctets(LECTURE, "image/png", new byte[CaptureController.TAILLE_MAX]).problem(415);
    }

    @Test
    void refuseLesAutresFormatsMemeDeguises() throws IOException {
        byte[] webp = "RIFF$\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);
        byte[] gif = encoder(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "gif");

        postOctets(LECTURE, "image/webp", webp).problem(415);
        postOctets(LECTURE, "multipart/form-data; boundary=x", "--x--".getBytes(StandardCharsets.US_ASCII))
                .problem(415);
        assertThat(postOctets(LECTURE, "image/png", webp).problem(415).texte("$.type")).isEqualTo("format-image");
        postOctets(LECTURE, "image/png", gif).problem(415);
        verify(lecteur, never()).lire(any());
    }

    @Test
    void uneImageAbimeeTropGrandeOuSansTicketEstIllisible() throws IOException {
        byte[] fixture = fixture("simple-braga.png");
        byte[] tropGrande = encoder(new BufferedImage(4001, 3000, BufferedImage.TYPE_BYTE_BINARY), "png");
        byte[] vide = encoder(new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB), "png");

        for (byte[] image : List.of(Arrays.copyOf(fixture, 2_000), tropGrande)) {
            assertThat(postOctets(LECTURE, "image/png", image).problem(422).texte("$.type"))
                    .isEqualTo("capture-illisible");
        }
        verify(lecteur, never()).lire(any());
        assertThat(postOctets(LECTURE, "image/png", vide).problem(422).texte("$.detail")).contains("à la main");
    }

    @Test
    void lectureIndisponible() throws IOException {
        doThrow(new LectureIndisponibleException("Une autre capture est en cours de lecture.")).when(lecteur)
                .lire(any());
        Rep r = postOctets(LECTURE, "image/png", fixture("simple-braga.png")).problem(503);
        assertThat(r.texte("$.type")).isEqualTo("lecture-indisponible");
        assertThat(r.texte("$.detail")).contains("en cours de lecture");

        doReturn(Optional.empty()).when(lecteur).lire(any());
        postOctets(LECTURE, "image/png", fixture("simple-braga.png")).problem(422);
    }

    private Rep lireSimple() throws IOException {
        Rep r = postOctets(LECTURE, "image/png", fixture("simple-braga.png")).attendu(200);
        assertThat(r.montant("$.coteTotale")).isEqualByComparingTo(new BigDecimal("1.40"));
        return r;
    }

    private byte[] fixture(String fichier) throws IOException {
        try (InputStream flux = getClass().getResourceAsStream("/captures/" + fichier)) {
            return flux.readAllBytes();
        }
    }

    private static byte[] encoder(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, sortie)).isTrue();
        return sortie.toByteArray();
    }
}
