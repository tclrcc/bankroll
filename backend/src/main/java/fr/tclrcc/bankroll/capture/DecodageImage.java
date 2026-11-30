package fr.tclrcc.bankroll.capture;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.http.HttpStatus;

import fr.tclrcc.bankroll.commun.api.ErreurApiException;

/**
 * Décode une capture PNG ou JPEG, en mémoire seulement. Le format est reconnu sur le contenu (l'en-tête HTTP ne prouve
 * rien) et les dimensions sont contrôlées avant de décoder les pixels.
 */
final class DecodageImage {

    private static final Set<String> FORMATS = Set.of("png", "jpeg");

    private DecodageImage() {
    }

    static BufferedImage decoder(byte[] octets) {
        // MemoryCacheImageInputStream : le flux par défaut d'ImageIO écrit un fichier temporaire.
        try (ImageInputStream flux = new MemoryCacheImageInputStream(new ByteArrayInputStream(octets))) {
            Iterator<ImageReader> lecteurs = ImageIO.getImageReaders(flux);
            ImageReader lecteur = lecteurs.hasNext() ? lecteurs.next() : null;
            if (lecteur == null || !FORMATS.contains(lecteur.getFormatName().toLowerCase(Locale.ROOT))) {
                throw new ErreurApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "format-image",
                        "Format d'image non géré", "Seules les images PNG et JPEG sont acceptées.", null);
            }
            try {
                lecteur.setInput(flux, true, true);
                if ((long) lecteur.getWidth(0) * lecteur.getHeight(0) > PretraitementCapture.PIXELS_MAX) {
                    throw illisible("L'image est trop grande : recadrez-la sur le ticket.", null);
                }
                return lecteur.read(0);
            } finally {
                lecteur.dispose();
            }
        } catch (ErreurApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // Les décodeurs du JDK lèvent aussi des RuntimeException sur une image abîmée.
            throw illisible("L'image est abîmée ou incomplète.", e);
        }
    }

    static ErreurApiException illisible(String detail, Throwable cause) {
        return new ErreurApiException(HttpStatus.UNPROCESSABLE_CONTENT, "capture-illisible", "Capture illisible", detail,
                cause);
    }
}
