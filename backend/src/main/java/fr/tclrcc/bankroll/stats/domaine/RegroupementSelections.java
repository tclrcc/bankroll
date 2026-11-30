package fr.tclrcc.bankroll.stats.domaine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Tableaux par sélection (SPEC §8) : famille, sport, version de skill, niveau de pari. Les valeurs sont regroupées
 * sans tenir compte de la casse (« Foot » et « foot »), avec l'écriture rencontrée en premier. Une sélection encore
 * EN_ATTENTE (ticket soldé par cash out) ne compte dans aucun taux.
 */
public final class RegroupementSelections {

    private RegroupementSelections() {
    }

    /** Trié par nombre de sélections jouées (gagnées + perdues) décroissant, puis par libellé. */
    public static List<LigneSelections> regrouper(List<TicketStat> tickets, Function<SelectionStat, String> cle) {
        Map<String, Groupe> groupes = new LinkedHashMap<>();
        for (TicketStat ticket : tickets) {
            for (SelectionStat s : ticket.selections()) {
                String valeur = cle.apply(s);
                Groupe groupe = groupes.computeIfAbsent(valeur.toLowerCase(Locale.ROOT), k -> new Groupe(valeur));
                switch (s.resultat()) {
                    case GAGNE -> groupe.gagnees++;
                    case PERDU -> groupe.perdues++;
                    case ANNULE -> groupe.annulees++;
                    case EN_ATTENTE -> { // ticket soldé par cash out : le résultat de la sélection ne compte pas
                    }
                }
                if (ticket.nbSelections() == 1) {
                    groupe.simples.add(ticket); // le gain du ticket est réel, quel que soit le résultat de la sélection
                }
            }
        }
        List<LigneSelections> lignes = new ArrayList<>();
        for (Groupe g : groupes.values()) {
            if (g.gagnees + g.perdues + g.annulees > 0 || !g.simples.isEmpty()) {
                lignes.add(new LigneSelections(g.libelle, g.gagnees, g.perdues, g.annulees,
                        Ratios.ratio(g.gagnees, (long) g.gagnees + g.perdues), LigneTickets.de(g.libelle, g.simples)));
            }
        }
        lignes.sort(Comparator.<LigneSelections>comparingInt(l -> -(l.nbGagnees() + l.nbPerdues()))
                .thenComparing(LigneSelections::cle, String.CASE_INSENSITIVE_ORDER));
        return lignes;
    }

    private static final class Groupe {
        final String libelle;
        int gagnees;
        int perdues;
        int annulees;
        final List<TicketStat> simples = new ArrayList<>();

        Groupe(String libelle) {
            this.libelle = libelle;
        }
    }
}
