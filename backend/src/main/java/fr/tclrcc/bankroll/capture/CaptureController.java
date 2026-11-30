package fr.tclrcc.bankroll.capture;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.tclrcc.bankroll.commun.api.ErreurApiException;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/captures")
class CaptureController {

    static final int TAILLE_MAX = 5 * 1024 * 1024;

    private final CaptureService service;

    CaptureController(CaptureService service) {
        this.service = service;
    }

    /**
     * Lit un ticket sur l'image envoyée dans le corps brut (pas de multipart, donc pas de fichier temporaire). Rien
     * n'est enregistré : la réponse pré-remplit l'écran de vérification.
     */
    @PostMapping(path = "/lecture", consumes = {MediaType.IMAGE_PNG_VALUE, MediaType.IMAGE_JPEG_VALUE})
    LectureCaptureDto lire(HttpServletRequest requete) throws IOException {
        if (requete.getContentLengthLong() > TAILLE_MAX) {
            throw tropLourde();
        }
        // La taille annoncée peut manquer ou mentir : on ne lit jamais plus d'un octet de trop.
        byte[] image = requete.getInputStream().readNBytes(TAILLE_MAX + 1);
        if (image.length > TAILLE_MAX) {
            throw tropLourde();
        }
        return service.lire(image);
    }

    private static ErreurApiException tropLourde() {
        return new ErreurApiException(HttpStatus.CONTENT_TOO_LARGE, "image-trop-lourde", "Image trop lourde",
                "L'image dépasse 5 Mo.", null);
    }
}
