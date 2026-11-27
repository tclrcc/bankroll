package fr.tclrcc.bankroll.proposition.domaine;

import java.time.LocalDate;

/** Champs qui identifient une proposition du journal, à défaut d'ID (SPEC §4.5). */
public record IdentitePari(LocalDate date, String sport, String match, String marche, String choix,
        String versionSkill) {
}
