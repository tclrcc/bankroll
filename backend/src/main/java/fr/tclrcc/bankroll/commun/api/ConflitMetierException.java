package fr.tclrcc.bankroll.commun.api;

import java.util.Map;

/**
 * Règle métier violée : 409 {@code ProblemDetail}. Le {@code type} est un identifiant court
 * (ex. {@code parametres-non-configures}) que le front peut tester.
 */
public class ConflitMetierException extends RuntimeException {

    private final String type;
    private final String titre;
    private final transient Map<String, Object> proprietes;

    public ConflitMetierException(String type, String titre, String detail) {
        this(type, titre, detail, Map.of());
    }

    public ConflitMetierException(String type, String titre, String detail, Map<String, Object> proprietes) {
        super(detail);
        this.type = type;
        this.titre = titre;
        this.proprietes = proprietes;
    }

    public String type() {
        return type;
    }

    public String titre() {
        return titre;
    }

    public Map<String, Object> proprietes() {
        return proprietes;
    }
}
