package fr.tclrcc.bankroll.ticket.domaine;

/** Statut d'un ticket (SPEC §4.3). */
public enum StatutTicket {
    EN_COURS,
    GAGNE,
    PERDU,
    REMBOURSE,
    CASH_OUT,
    ANNULE;

    /** Un ticket réglé a un gain net ; un ticket EN_COURS n'en a pas. */
    public boolean estRegle() {
        return this != EN_COURS;
    }

    /** Statuts que seul Tony pose ; la dérivation depuis les sélections ne les produit jamais (SPEC §5.2). */
    public boolean estManuel() {
        return this == CASH_OUT || this == ANNULE;
    }

    /** Seuls GAGNE et REMBOURSE ont un montant crédité par Betclic à saisir (SPEC §5.1). */
    public boolean accepteGainCredite() {
        return this == GAGNE || this == REMBOURSE;
    }
}
