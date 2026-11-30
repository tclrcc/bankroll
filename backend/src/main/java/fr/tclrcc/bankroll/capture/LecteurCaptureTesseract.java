package fr.tclrcc.bankroll.capture;

import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import fr.tclrcc.bankroll.capture.domaine.ConsolidationLectures;
import fr.tclrcc.bankroll.capture.domaine.ParseurTicketBetclic;
import fr.tclrcc.bankroll.capture.domaine.TicketLu;

/**
 * Lecture locale par Tesseract (SPEC §13). Une seconde passe, à une autre échelle, n'a lieu que si la première laisse
 * un doute. Une seule lecture à la fois : la mémoire du conteneur est comptée.
 */
@Component
class LecteurCaptureTesseract implements LecteurCapture {

    private final ProcessusTesseract tesseract;
    private final CaptureProperties proprietes;
    private final Semaphore uneSeuleLecture = new Semaphore(1, true);

    LecteurCaptureTesseract(CaptureProperties proprietes) {
        this.proprietes = proprietes;
        this.tesseract = new ProcessusTesseract(proprietes.commande(), proprietes.delai());
    }

    @Override
    public Optional<TicketLu> lire(BufferedImage image) {
        reserver();
        try {
            int facteur = PretraitementCapture.facteur(image.getWidth());
            TicketLu premiere = passe(image, facteur);
            if (ConsolidationLectures.estSure(premiere)) {
                return Optional.of(premiere);
            }
            TicketLu seconde = passe(image, PretraitementCapture.facteurDeSecours(facteur));
            return Optional.ofNullable(ConsolidationLectures.consolider(premiere, seconde));
        } finally {
            uneSeuleLecture.release();
        }
    }

    private TicketLu passe(BufferedImage image, int facteur) {
        return ParseurTicketBetclic.lire(tesseract.lire(PretraitementCapture.preparer(image, facteur)))
                .map(ConsolidationLectures::confirmerParControles)
                .orElse(null);
    }

    private void reserver() {
        try {
            if (!uneSeuleLecture.tryAcquire(proprietes.attente().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new LectureIndisponibleException("Une autre capture est en cours de lecture.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LectureIndisponibleException("La lecture de la capture a été interrompue.", e);
        }
    }
}
