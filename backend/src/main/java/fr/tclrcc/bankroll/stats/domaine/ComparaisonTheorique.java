package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/**
 * Comparaison théorique (SPEC §5.6) : gain si Tony avait joué chaque proposition « Principal » en simple à 1 unité,
 * d'après le résultat G/P/R et la cote du journal, contre le gain réel de la période.
 *
 * @param mises         Σ des unités engagées (une par proposition G, P ou R)
 * @param gainTheorique G : {@code unité × (cote − 1)}, P : {@code −unité}, R : 0 ; chaque gain est arrondi au centime
 * @param gainReel      gain net des tickets réglés non freebet de la période
 * @param ecart         {@code gainReel − gainTheorique}
 */
public record ComparaisonTheorique(int nbPropositions, int nbGagnees, int nbPerdues, int nbRemboursees,
        BigDecimal mises, BigDecimal gainTheorique, BigDecimal roiTheorique, BigDecimal gainReel, BigDecimal roiReel,
        BigDecimal ecart) {

    private static final String PRINCIPAL = "principal";

    /**
     * @param propositions propositions du journal encore présentes ({@code vueAuDernierImport}) ; sont retenues celles
     *                     dont le statut est « Principal » (casse et accents ignorés), datées de la période, avec une
     *                     cote et un résultat G, P ou R
     * @param unite        unité de mise à la date de la proposition (SPEC §5.5)
     * @param reel         bilan réel de la période (tickets réglés non freebet)
     */
    public static ComparaisonTheorique calculer(List<PropositionStat> propositions, LocalDate du, LocalDate au,
            Function<LocalDate, BigDecimal> unite, LigneTickets reel) {
        int gagnees = 0;
        int perdues = 0;
        int remboursees = 0;
        BigDecimal mises = BigDecimal.ZERO;
        BigDecimal gain = BigDecimal.ZERO;
        for (PropositionStat p : propositions) {
            if (!estPrincipal(p.statutProposition()) || p.cote() == null
                    || !PerimetreStats.dansLaPeriode(p.date(), du, au)) {
                continue;
            }
            BigDecimal u = Montants.euros(unite.apply(p.date()));
            switch (p.resultat()) {
                case GAGNE -> {
                    gagnees++;
                    gain = gain.add(Montants.euros(u.multiply(p.cote().subtract(BigDecimal.ONE))));
                }
                case PERDU -> {
                    perdues++;
                    gain = gain.subtract(u);
                }
                case REMBOURSE -> remboursees++;
                case EN_ATTENTE -> {
                    continue;
                }
            }
            mises = mises.add(u);
        }
        mises = Montants.euros(mises);
        gain = Montants.euros(gain);
        return new ComparaisonTheorique(gagnees + perdues + remboursees, gagnees, perdues, remboursees, mises, gain,
                Ratios.ratio(gain, mises), reel.gainNet(), reel.roi(), Montants.euros(reel.gainNet().subtract(gain)));
    }

    static boolean estPrincipal(String statut) {
        if (statut == null) {
            return false;
        }
        String sansAccents = Normalizer.normalize(statut, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sansAccents.strip().toLowerCase(Locale.ROOT).equals(PRINCIPAL);
    }
}
