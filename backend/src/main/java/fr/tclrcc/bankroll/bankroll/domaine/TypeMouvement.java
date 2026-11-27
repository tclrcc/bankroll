package fr.tclrcc.bankroll.bankroll.domaine;

/** Type de mouvement entre la banque et le compte Betclic (SPEC §4.2). */
public enum TypeMouvement {
    DEPOT,
    RETRAIT,
    /** Alimente le solde freebet, pas la bankroll en €. */
    FREEBET_RECU,
    /** Montant signé, pour recaler sur le solde réel Betclic. */
    AJUSTEMENT
}
