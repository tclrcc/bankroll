package fr.tclrcc.bankroll.capture.domaine;

/** Pourquoi un champ lu est « à vérifier » (SPEC §13). */
public enum Doute {
    /** Confiance de l'OCR faible, ou deux lectures différentes. Levé si les deux lectures sont identiques. */
    CONFIANCE,
    /** Nombre réparé (virgule ajoutée, O lu pour 0…). Levé si un contrôle de cote le confirme. */
    REPARATION,
    /** Disposition ambiguë (choix ou marché sur plusieurs lignes, score mal lu entre les équipes). */
    STRUCTURE,
    /** Champ illisible ou absent de la capture. */
    ABSENT
}
