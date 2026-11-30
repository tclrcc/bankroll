package fr.tclrcc.bankroll.stats.domaine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import fr.tclrcc.bankroll.ticket.domaine.SelectionsFatales;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * « Sélections fatales seules » (SPEC §5.6) par famille, marché et statut de proposition.
 *
 * @param nbCombinesPerdus combinés PERDU du périmètre (avec ou sans sélection fatale seule)
 */
public record Fatales(int nbCombinesPerdus, List<LigneFatales> parFamille, List<LigneFatales> parMarche,
        List<LigneFatales> parStatutProposition) {

    /** @param tickets périmètre des statistiques (réglés, hors freebet) */
    public static Fatales calculer(List<TicketStat> tickets) {
        List<TicketStat> combines = tickets.stream().filter(TicketStat::estCombine).toList();
        int perdus = (int) combines.stream().filter(t -> t.statut() == StatutTicket.PERDU).count();
        return new Fatales(perdus,
                par(combines, ClesSelection.FAMILLE),
                par(combines, ClesSelection.MARCHE),
                par(combines, ClesSelection.STATUT_PROPOSITION));
    }

    private static List<LigneFatales> par(List<TicketStat> combines, Function<SelectionStat, String> cle) {
        Map<String, int[]> compteurs = new LinkedHashMap<>(); // [fatales, enCombine]
        Map<String, String> libelles = new LinkedHashMap<>();
        for (TicketStat ticket : combines) {
            SelectionStat fatale = SelectionsFatales
                    .fataleSeule(ticket.statut(), ticket.selections(), SelectionStat::resultat).orElse(null);
            for (SelectionStat s : ticket.selections()) {
                if (s.resultat() != ResultatSelection.GAGNE && s.resultat() != ResultatSelection.PERDU) {
                    continue;
                }
                String valeur = cle.apply(s);
                String normalisee = valeur.toLowerCase(Locale.ROOT);
                libelles.putIfAbsent(normalisee, valeur);
                int[] c = compteurs.computeIfAbsent(normalisee, k -> new int[2]);
                c[1]++;
                if (s == fatale) {
                    c[0]++;
                }
            }
        }
        List<LigneFatales> lignes = new ArrayList<>();
        compteurs.forEach((k, c) -> lignes.add(new LigneFatales(libelles.get(k), c[0], c[1], Ratios.ratio(c[0], c[1]))));
        lignes.sort(Comparator.<LigneFatales>comparingInt(l -> -l.nbFatales())
                .thenComparingInt(l -> -l.nbEnCombine())
                .thenComparing(LigneFatales::cle, String.CASE_INSENSITIVE_ORDER));
        return lignes;
    }
}
