package fr.tclrcc.bankroll.parametres.domaine;

/** Mode de calcul de l'unité de mise (SPEC §4.1). */
public enum ModeUnite {
    /** valeurUnite en €. */
    FIXE,
    /** valeurUnite en % de la bankroll au 1er du mois. */
    POURCENTAGE
}
