package fr.tclrcc.bankroll.commun.api;

/** Ressource désignée par l'URL absente : 404 {@code ProblemDetail}. */
public class RessourceIntrouvableException extends RuntimeException {

    public RessourceIntrouvableException(String ressource, Object id) {
        super(ressource + " " + id + " introuvable.");
    }
}
