package fr.tclrcc.bankroll.capture.domaine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Construit les mots qu'un OCR rendrait pour un ticket Betclic, aux positions mesurées sur les captures réelles
 * (agrandies × 3) : libellés à gauche, choix et marché décalés par l'icône, match centré, montants à droite.
 */
final class CaptureFactice {

    private static final int LARGEUR_LETTRE = 14;
    private static final int HAUTEUR = 28;
    private static final int GAUCHE = 50;
    private static final int TEXTE = 110;
    private static final int DROITE = 1490;
    private static final int AXE = (GAUCHE + DROITE) / 2;
    /** Demi-largeur de la pastille du score effacée. */
    private static final int DEMI_PASTILLE = 75;

    private final List<MotLu> mots = new ArrayList<>();
    private int y = 40;
    private int decalageX;

    static CaptureFactice ticket(String entete) {
        CaptureFactice capture = new CaptureFactice();
        capture.mots(entete, GAUCHE, capture.y, 95);
        capture.y += 150;
        return capture;
    }

    static CaptureFactice sansEntete() {
        CaptureFactice capture = new CaptureFactice();
        capture.y += 150;
        return capture;
    }

    /** Choix, marché et cote ; l'icône du ballon est lue « © ». */
    CaptureFactice pari(String choix, String marche, String cote) {
        return pari(choix, marche, cote, 95);
    }

    CaptureFactice pari(String choix, String marche, String cote, int confianceChoix) {
        mots.add(new MotLu("©", GAUCHE - 3, y + 21, 39, 39, 94));
        mots(choix, TEXTE, y, confianceChoix);
        if (marche != null) {
            mots(marche, TEXTE, y + 50, 95);
        }
        if (cote != null) {
            aDroite(cote, y + 20, 42);
        }
        y += 110;
        return this;
    }

    /** Ligne de texte supplémentaire sous le marché (retour à la ligne). */
    CaptureFactice suite(String texte) {
        mots(texte, TEXTE, y - 10, 95);
        y += 50;
        return this;
    }

    /** Encadré en direct, pastille du score effacée : les noms entourent un grand vide. */
    CaptureFactice direct(String domicile, String exterieur) {
        mots(domicile, AXE - DEMI_PASTILLE - largeur(domicile), y, 95);
        mots(exterieur, AXE + DEMI_PASTILLE, y, 95);
        y += 75;
        return this;
    }

    /** Ligne centrée : encadré d'avant-match, minute, date… */
    CaptureFactice centre(String texte) {
        mots(texte, AXE - largeur(texte) / 2, y, 95);
        y += 75;
        return this;
    }

    CaptureFactice pied(String coteTotale, String mise, String gains) {
        y += 60;
        for (String[] ligne : new String[][] {{"Cote totale", coteTotale}, {"Mise", mise}, {"Gains possibles", gains}}) {
            if (ligne[1] != null) {
                mots(ligne[0], GAUCHE, y, 95);
                aDroite(ligne[1], y, 34);
                y += 85;
            }
        }
        return this;
    }

    /** Texte quelconque (bruit, second ticket) collé au bord gauche. */
    CaptureFactice texteAGauche(String texte) {
        y += 60;
        mots(texte, GAUCHE, y, 95);
        y += 120;
        return this;
    }

    /** Capture moins bien recadrée : tout est décalé vers la droite. */
    CaptureFactice decaler(int pixels) {
        decalageX = pixels;
        return this;
    }

    List<MotLu> lire() {
        List<MotLu> melanges = new ArrayList<>();
        for (MotLu m : mots) {
            melanges.add(new MotLu(m.texte(), m.x() + decalageX, m.y(), m.largeur(), m.hauteur(), m.confiance()));
        }
        // L'ordre des mots de l'OCR n'est pas fiable : le parseur ne doit pas en dépendre.
        Collections.shuffle(melanges, new Random(11));
        return melanges;
    }

    private void aDroite(String texte, int haut, int hauteur) {
        int x = DROITE - largeur(texte);
        for (String mot : texte.split(" ")) {
            mots.add(new MotLu(mot, x, haut, mot.length() * LARGEUR_LETTRE, hauteur, 95));
            x += (mot.length() + 1) * LARGEUR_LETTRE;
        }
    }

    private void mots(String texte, int x, int haut, int confiance) {
        for (String mot : texte.split(" ")) {
            mots.add(new MotLu(mot, x, haut, mot.length() * LARGEUR_LETTRE, HAUTEUR, confiance));
            x += (mot.length() + 1) * LARGEUR_LETTRE;
        }
    }

    private static int largeur(String texte) {
        return texte.length() * LARGEUR_LETTRE;
    }
}
