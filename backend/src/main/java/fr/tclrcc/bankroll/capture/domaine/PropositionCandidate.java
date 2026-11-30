package fr.tclrcc.bankroll.capture.domaine;

import java.time.LocalDate;

/** Ce qu'il faut d'une proposition du journal pour la rapprocher d'une sélection lue. */
public record PropositionCandidate(long id, LocalDate date, String match, String marche, String choix,
        String statutProposition, int ligne) {

    boolean retiree() {
        return statutProposition != null && Textes.sansAccents(statutProposition).strip().startsWith("retire");
    }
}
