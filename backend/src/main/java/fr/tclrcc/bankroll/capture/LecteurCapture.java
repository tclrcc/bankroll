package fr.tclrcc.bankroll.capture;

import java.awt.image.BufferedImage;
import java.util.Optional;

import fr.tclrcc.bankroll.capture.domaine.TicketLu;

/**
 * Lit un ticket sur une capture. Le contrat rend un ticket structuré, pas du texte : un autre moteur (un modèle de
 * vision, par exemple) peut remplacer Tesseract sans toucher au reste (SPEC §13).
 */
public interface LecteurCapture {

    /**
     * @return vide si aucun ticket n'est lisible sur l'image
     * @throws LectureIndisponibleException si le moteur ne peut pas répondre (absent, occupé, trop long)
     */
    Optional<TicketLu> lire(BufferedImage image);
}
