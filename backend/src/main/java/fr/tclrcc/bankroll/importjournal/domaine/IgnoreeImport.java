package fr.tclrcc.bankroll.importjournal.domaine;

/** Ligne du journal ignorée par l'import, avec sa raison (SPEC §7). */
public record IgnoreeImport(int ligne, String raison) {
}
