package fr.tclrcc.bankroll.importjournal;

import jakarta.persistence.Embeddable;

/** Ligne du journal ignorée lors d'un import, et pourquoi. */
@Embeddable
public record LigneIgnoree(int ligne, String raison) {
}
