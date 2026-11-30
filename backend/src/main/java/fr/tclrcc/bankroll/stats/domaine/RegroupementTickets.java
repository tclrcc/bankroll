package fr.tclrcc.bankroll.stats.domaine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.Ressenti;

/**
 * Tableaux par ticket (SPEC §8) : catégorie, nombre de sélections, origine, ressenti. Les lignes vides sont omises.
 */
public final class RegroupementTickets {

    /** Clé d'un ressenti non renseigné. */
    public static final String AUCUN_RESSENTI = "AUCUN";
    private static final int PLAFOND_SELECTIONS = 5;

    private RegroupementTickets() {
    }

    /** Dans l'ordre des catégories (puis libellé). */
    public static List<LigneTickets> parCategorie(List<TicketStat> tickets) {
        Map<String, List<TicketStat>> groupes = grouper(tickets, TicketStat::categorie);
        Map<String, Integer> ordres = new LinkedHashMap<>();
        tickets.forEach(t -> ordres.putIfAbsent(t.categorie(), t.ordreCategorie()));
        return groupes.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, List<TicketStat>>>comparingInt(e -> ordres.get(e.getKey()))
                        .thenComparing(Map.Entry::getKey))
                .map(e -> LigneTickets.de(e.getKey(), e.getValue()))
                .toList();
    }

    /** « 1 », « 2 », « 3 », « 4 », « 5+ » (clés dans cet ordre). */
    public static List<LigneTickets> parNombreSelections(List<TicketStat> tickets) {
        return dansLOrdre(tickets, t -> libelleNombre(t.nbSelections()),
                List.of("1", "2", "3", "4", PLAFOND_SELECTIONS + "+"));
    }

    static String libelleNombre(int nbSelections) {
        return nbSelections >= PLAFOND_SELECTIONS ? PLAFOND_SELECTIONS + "+" : String.valueOf(nbSelections);
    }

    /** Clés SKILL, PERSO, MIXTE. */
    public static List<LigneTickets> parOrigine(List<TicketStat> tickets) {
        return dansLOrdre(tickets, t -> t.origine().name(),
                List.of(Origine.SKILL.name(), Origine.PERSO.name(), Origine.MIXTE.name()));
    }

    /** Clés SUIVI_ANALYSE, CONTRE_ANALYSE, SANS_AVIS, puis {@link #AUCUN_RESSENTI}. */
    public static List<LigneTickets> parRessenti(List<TicketStat> tickets) {
        return dansLOrdre(tickets, t -> t.ressenti() == null ? AUCUN_RESSENTI : t.ressenti().name(),
                List.of(Ressenti.SUIVI_ANALYSE.name(), Ressenti.CONTRE_ANALYSE.name(), Ressenti.SANS_AVIS.name(),
                        AUCUN_RESSENTI));
    }

    private static List<LigneTickets> dansLOrdre(List<TicketStat> tickets, Function<TicketStat, String> cle,
            List<String> ordre) {
        Map<String, List<TicketStat>> groupes = grouper(tickets, cle);
        List<LigneTickets> lignes = new ArrayList<>();
        for (String k : ordre) {
            List<TicketStat> groupe = groupes.get(k);
            if (groupe != null) {
                lignes.add(LigneTickets.de(k, groupe));
            }
        }
        return lignes;
    }

    private static Map<String, List<TicketStat>> grouper(List<TicketStat> tickets, Function<TicketStat, String> cle) {
        Map<String, List<TicketStat>> groupes = new LinkedHashMap<>();
        for (TicketStat t : tickets) {
            groupes.computeIfAbsent(cle.apply(t), k -> new ArrayList<>()).add(t);
        }
        return groupes;
    }
}
