package fr.tclrcc.bankroll.securite;

/** Utilisateur connecté, renvoyé par {@code GET /api/auth/me} et par la connexion. */
public record CurrentUser(String utilisateur) {
}
