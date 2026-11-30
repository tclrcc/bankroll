package fr.tclrcc.bankroll.stats.domaine;

import java.time.LocalDate;
import java.util.List;

/** Assemble les statistiques d'une période (SPEC §5.6, §8). */
public final class CalculStats {

    public static final String CLE_TOTAL = "Total";

    private CalculStats() {
    }

    /** @param du et @param au journées de jeu, bornes incluses ; null = sans borne */
    public static Statistiques calculer(DonneesStats donnees, LocalDate du, LocalDate au) {
        List<TicketStat> perimetre = PerimetreStats.reglesHorsFreebet(donnees.tickets(), du, au);
        LigneTickets global = LigneTickets.de(CLE_TOTAL, perimetre);
        return new Statistiques(du, au, global,
                BilanFreebets.de(PerimetreStats.freebetsRegles(donnees.tickets(), du, au)),
                CourbeBankroll.calculer(donnees.capitalInitial(), donnees.mouvements(), donnees.ticketsBankroll(), donnees.dateDebut(), du, au),
                RegroupementTickets.parCategorie(perimetre),
                RegroupementTickets.parNombreSelections(perimetre),
                RegroupementTickets.parOrigine(perimetre),
                RegroupementTickets.parRessenti(perimetre),
                RegroupementSelections.regrouper(perimetre, ClesSelection.FAMILLE),
                RegroupementSelections.regrouper(perimetre, ClesSelection.SPORT),
                RegroupementSelections.regrouper(perimetre, ClesSelection.VERSION_SKILL),
                RegroupementSelections.regrouper(perimetre, ClesSelection.NIVEAU_PARI),
                Fatales.calculer(perimetre),
                ComparaisonTheorique.calculer(donnees.propositions(), du, au, donnees.unite(), global));
    }
}
