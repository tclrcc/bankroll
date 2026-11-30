package fr.tclrcc.bankroll.capture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.capture.domaine.MotLu;

/** Échecs du processus, avec de faux exécutables (les arguments de Tesseract leur sont ajoutés). */
class ProcessusTesseractTest {

    private static final byte[] IMAGE = new byte[300_000];

    private static ProcessusTesseract script(String script, Duration delai) {
        return new ProcessusTesseract(List.of("sh", "-c", script), delai);
    }

    @Test
    void litLesMotsDuTsvSansSeBloquerSurUneGrosseImage() {
        String tsv = "level\\tpage_num\\tblock_num\\tpar_num\\tline_num\\tword_num\\tleft\\ttop\\twidth\\theight\\tconf\\ttext\\n"
                + "4\\t1\\t1\\t1\\t1\\t0\\t5\\t6\\t70\\t8\\t-1\\t\\n"
                + "5\\t1\\t1\\t1\\t1\\t1\\t5\\t6\\t7\\t8\\t96.84\\tNul\\n"
                + "5\\t1\\t1\\t1\\t1\\t2\\t5\\t6\\t7\\t8\\t0\\t \\n";
        // Remplit la sortie avant de lire l'entrée : bloquerait si l'échange n'était pas parallèle.
        List<MotLu> mots = script("printf '" + tsv + "'; head -c 200000 /dev/zero | tr '\\0' 'x'; cat > /dev/null",
                Duration.ofSeconds(10)).lire(IMAGE);

        assertThat(mots).containsExactly(new MotLu("Nul", 5, 6, 7, 8, 96));
    }

    @Test
    void arreteUneLectureTropLongue() {
        long debut = System.nanoTime();

        assertThatThrownBy(() -> script("sleep 30", Duration.ofMillis(200)).lire(IMAGE))
                .isInstanceOf(LectureIndisponibleException.class).hasMessageContaining("trop de temps");
        assertThat(Duration.ofNanos(System.nanoTime() - debut)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void signaleUnCodeDErreurOuUnBinaireAbsent() {
        assertThatThrownBy(() -> script("exit 3", Duration.ofSeconds(5)).lire(IMAGE))
                .isInstanceOf(LectureIndisponibleException.class).hasMessageContaining("code 3");
        assertThatThrownBy(() -> new ProcessusTesseract(List.of("/introuvable/tesseract"), Duration.ofSeconds(5))
                .lire(IMAGE))
                .isInstanceOf(LectureIndisponibleException.class).hasMessageContaining("introuvable");
    }
}
