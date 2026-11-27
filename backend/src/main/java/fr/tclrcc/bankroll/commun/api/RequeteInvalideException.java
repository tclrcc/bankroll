package fr.tclrcc.bankroll.commun.api;

/** Requête incohérente au-delà de la validation de champs (référence inconnue, champ requis selon le cas) : 400. */
public class RequeteInvalideException extends RuntimeException {

    public RequeteInvalideException(String detail) {
        super(detail);
    }
}
