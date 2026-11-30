package fr.tclrcc.bankroll.stats.domaine;

import java.time.LocalDate;
import java.util.List;

/**
 * Réponse de {@code GET /api/stats} (SPEC §5.6 et §8). Tous les tableaux portent sur les tickets réglés non freebet
 * dont la journée de jeu est dans la période ({@code du} et {@code au} inclus, null = sans borne) ; les freebets
 * sont présentés à part.
 */
public record Statistiques(LocalDate du, LocalDate au, LigneTickets global, BilanFreebets freebets,
        CourbeBankroll courbe, List<LigneTickets> parCategorie, List<LigneTickets> parNombreSelections,
        List<LigneTickets> parOrigine, List<LigneTickets> parRessenti, List<LigneSelections> parFamille,
        List<LigneSelections> parSport, List<LigneSelections> parVersionSkill, List<LigneSelections> parNiveauPari,
        Fatales fatales, ComparaisonTheorique theorique) {
}
