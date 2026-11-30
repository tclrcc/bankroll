package fr.tclrcc.bankroll.capture;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Prépare une capture Betclic pour l'OCR (SPEC §13), entièrement en mémoire :
 * <ol>
 * <li>la pastille sombre du score est effacée (elle fait mal lire le nom des équipes) ;</li>
 * <li>seul le canal rouge est gardé : cadres et minute en direct (rouges) et fond jaune de la cote deviennent presque
 * blancs, le texte noir reste noir ;</li>
 * <li>l'image est agrandie (bicubique), jamais au-delà de {@link #PIXELS_MAX}.</li>
 * </ol>
 */
final class PretraitementCapture {

    /** Taille maximale de l'image reçue comme de l'image agrandie. */
    static final long PIXELS_MAX = 12_000_000;

    /** Gris-bleu de la pastille du score. */
    private static final int PASTILLE_R = 85;
    private static final int PASTILLE_V = 91;
    private static final int PASTILLE_B = 105;
    private static final int TOLERANCE = 18;
    /** Suite horizontale minimale de la couleur de la pastille (bien plus longue qu'un trait de lettre). */
    private static final int SUITE_MIN = 10;
    /** Les chiffres blancs coupent la pastille en deux : on recolle les suites séparées d'au plus ce nombre de lignes. */
    private static final int ECART_MAX = 12;
    private static final int PASTILLE_LARGEUR_MIN = 20;
    private static final int PASTILLE_HAUTEUR_MIN = 10;
    private static final int MARGE = 3;

    private PretraitementCapture() {
    }

    /** Facteur d'agrandissement de la première passe : une capture PC (environ 500 px de large) est triplée. */
    static int facteur(int largeur) {
        return largeur < 800 ? 3 : largeur < 1400 ? 2 : 1;
    }

    /** Facteur de la seconde passe, tentée si la première lecture est incomplète ou incohérente. */
    static int facteurDeSecours(int facteur) {
        return facteur == 2 ? 3 : 2;
    }

    /** Image prête pour l'OCR, au format PGM (niveaux de gris, sans compression). */
    static byte[] preparer(BufferedImage source, int facteur) {
        BufferedImage rouge = canalRougeSansPastilles(source);
        return pgm(agrandir(rouge, facteur));
    }

    private static BufferedImage canalRougeSansPastilles(BufferedImage source) {
        int largeur = source.getWidth();
        int hauteur = source.getHeight();
        BufferedImage sortie = new BufferedImage(largeur, hauteur, BufferedImage.TYPE_BYTE_GRAY);
        byte[] gris = ((DataBufferByte) sortie.getRaster().getDataBuffer()).getData();
        List<Zone> zones = new ArrayList<>();
        int[] ligne = new int[largeur];
        for (int y = 0; y < hauteur; y++) {
            source.getRGB(0, y, largeur, 1, ligne, 0, largeur);
            int debut = -1;
            for (int x = 0; x < largeur; x++) {
                int argb = ligne[x];
                int alpha = argb >>> 24;
                // Fond blanc sous les pixels transparents.
                gris[y * largeur + x] = (byte) ((((argb >> 16) & 0xff) * alpha + 255 * (255 - alpha)) / 255);
                if (estPastille(argb)) {
                    debut = debut < 0 ? x : debut;
                } else if (debut >= 0) {
                    ajouterSuite(zones, debut, x - 1, y);
                    debut = -1;
                }
            }
            if (debut >= 0) {
                ajouterSuite(zones, debut, largeur - 1, y);
            }
        }
        for (Zone zone : zones) {
            if (zone.estPastille()) {
                zone.effacer(gris, largeur, hauteur);
            }
        }
        return sortie;
    }

    private static boolean estPastille(int argb) {
        return Math.abs(((argb >> 16) & 0xff) - PASTILLE_R) <= TOLERANCE
                && Math.abs(((argb >> 8) & 0xff) - PASTILLE_V) <= TOLERANCE
                && Math.abs((argb & 0xff) - PASTILLE_B) <= TOLERANCE;
    }

    private static void ajouterSuite(List<Zone> zones, int gauche, int droite, int y) {
        if (droite - gauche + 1 < SUITE_MIN) {
            return;
        }
        for (int i = zones.size() - 1; i >= 0; i--) {
            if (zones.get(i).absorber(gauche, droite, y)) {
                return;
            }
        }
        zones.add(new Zone(gauche, droite, y));
    }

    private static BufferedImage agrandir(BufferedImage image, int facteur) {
        double echelle = Math.min(facteur,
                Math.sqrt((double) PIXELS_MAX / ((long) image.getWidth() * image.getHeight())));
        if (echelle <= 1) {
            return image;
        }
        int largeur = (int) (image.getWidth() * echelle);
        int hauteur = (int) (image.getHeight() * echelle);
        BufferedImage sortie = new BufferedImage(largeur, hauteur, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = sortie.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, largeur, hauteur);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(image, 0, 0, largeur, hauteur, null);
        } finally {
            g.dispose();
        }
        return sortie;
    }

    private static byte[] pgm(BufferedImage image) {
        byte[] entete = ("P5\n" + image.getWidth() + " " + image.getHeight() + "\n255\n")
                .getBytes(StandardCharsets.US_ASCII);
        byte[] pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        byte[] sortie = new byte[entete.length + pixels.length];
        System.arraycopy(entete, 0, sortie, 0, entete.length);
        System.arraycopy(pixels, 0, sortie, entete.length, pixels.length);
        return sortie;
    }

    /** Rectangle englobant des suites horizontales voisines de la couleur de la pastille. */
    private static final class Zone {

        private int gauche;
        private int droite;
        private final int haut;
        private int bas;

        Zone(int gauche, int droite, int y) {
            this.gauche = gauche;
            this.droite = droite;
            this.haut = y;
            this.bas = y;
        }

        boolean absorber(int autreGauche, int autreDroite, int y) {
            if (y - bas > ECART_MAX || autreGauche > droite + MARGE || autreDroite < gauche - MARGE) {
                return false;
            }
            gauche = Math.min(gauche, autreGauche);
            droite = Math.max(droite, autreDroite);
            bas = y;
            return true;
        }

        boolean estPastille() {
            int largeur = droite - gauche + 1;
            int hauteur = bas - haut + 1;
            return largeur >= PASTILLE_LARGEUR_MIN && hauteur >= PASTILLE_HAUTEUR_MIN && largeur <= 6 * hauteur;
        }

        void effacer(byte[] gris, int largeurImage, int hauteurImage) {
            int x0 = Math.max(0, gauche - MARGE);
            int x1 = Math.min(largeurImage - 1, droite + MARGE);
            for (int y = Math.max(0, haut - MARGE); y <= Math.min(hauteurImage - 1, bas + MARGE); y++) {
                for (int x = x0; x <= x1; x++) {
                    gris[y * largeurImage + x] = (byte) 255;
                }
            }
        }
    }
}
