package fr.tclrcc.bankroll.importjournal.domaine;

/** Ce qui a lancé un import (SPEC §7 : bouton « Synchroniser » ou tâche planifiée). */
public enum Declencheur {
    MANUEL,
    PLANIFIE
}
