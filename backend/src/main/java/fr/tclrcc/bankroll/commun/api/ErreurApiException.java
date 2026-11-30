package fr.tclrcc.bankroll.commun.api;

import org.springframework.http.HttpStatus;

/**
 * Erreur dont l'appelant fixe le statut : {@code ProblemDetail} avec un {@code type} court que le front peut tester.
 * Le message est destiné à l'utilisateur.
 */
public class ErreurApiException extends RuntimeException {

    private final HttpStatus statut;
    private final String type;
    private final String titre;

    public ErreurApiException(HttpStatus statut, String type, String titre, String detail, Throwable cause) {
        super(detail, cause);
        this.statut = statut;
        this.type = type;
        this.titre = titre;
    }

    public HttpStatus statut() {
        return statut;
    }

    public String type() {
        return type;
    }

    public String titre() {
        return titre;
    }
}
