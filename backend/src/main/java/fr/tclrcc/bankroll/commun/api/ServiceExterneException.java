package fr.tclrcc.bankroll.commun.api;

/**
 * Un service externe (ex. Google Sheets) a échoué : 502 {@code ProblemDetail}. Le message est destiné à l'utilisateur
 * et ne contient jamais de secret.
 */
public class ServiceExterneException extends RuntimeException {

    public ServiceExterneException(String message) {
        super(message);
    }
}
