package fr.tclrcc.bankroll.capture.domaine;

/**
 * Un mot rendu par l'OCR, avec sa boîte (en pixels de l'image lue, origine en haut à gauche).
 *
 * @param confiance de 0 à 100
 */
public record MotLu(String texte, int x, int y, int largeur, int hauteur, int confiance) {

    public int droite() {
        return x + largeur;
    }

    public int bas() {
        return y + hauteur;
    }

    public int milieuY() {
        return y + hauteur / 2;
    }
}
