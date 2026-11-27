package fr.tclrcc.bankroll.importjournal.domaine;

import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;

/** Ligne valide du journal et sa clé stable (suffixe d'occurrence compris). */
public record PropositionAvecCle(String cleStable, PropositionLue proposition) {
}
