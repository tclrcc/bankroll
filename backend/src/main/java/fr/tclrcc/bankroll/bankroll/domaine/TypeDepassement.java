package fr.tclrcc.bankroll.bankroll.domaine;

/** Règles du cadre de mise (SPEC §6). */
public enum TypeDepassement {
    PLAFOND_SOIREE(true),
    STOP_LOSS_HEBDO(true),
    STOP_LOSS_MENSUEL(true),
    BUDGET_DEPOT(true),
    /** Avertissement orange, n'empêche pas l'enregistrement. */
    MISE_SUPERIEURE_5_UNITES(false);

    private final boolean bloquant;

    TypeDepassement(boolean bloquant) {
        this.bloquant = bloquant;
    }

    /** Bloquant = enregistrement possible seulement avec « Je dépasse volontairement ma limite » + motif. */
    public boolean bloquant() {
        return bloquant;
    }
}
