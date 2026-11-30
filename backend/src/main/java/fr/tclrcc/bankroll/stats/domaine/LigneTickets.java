package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.util.List;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/**
 * Bilan d'un groupe de tickets réglés non freebet (SPEC §5.6).
 *
 * @param roi          {@code Σ gainNet / Σ mise} (ratio), null sans mise
 * @param tauxReussite {@code nbGagnes / (nbGagnes + nbPerdus + nbCashOut)} (ratio), null sans ticket décisif ;
 *                     les remboursés sont exclus
 */
public record LigneTickets(String cle, int nbTickets, int nbGagnes, int nbPerdus, int nbCashOut, int nbRembourses,
        BigDecimal mises, BigDecimal gainNet, BigDecimal roi, BigDecimal tauxReussite) {

    /** @param tickets tickets du périmètre ({@link PerimetreStats#reglesHorsFreebet}) : ni EN_COURS, ni ANNULE, ni freebet */
    public static LigneTickets de(String cle, List<TicketStat> tickets) {
        int gagnes = 0;
        int perdus = 0;
        int cashOut = 0;
        int rembourses = 0;
        BigDecimal mises = BigDecimal.ZERO;
        BigDecimal gain = BigDecimal.ZERO;
        for (TicketStat t : tickets) {
            switch (t.statut()) {
                case GAGNE -> gagnes++;
                case PERDU -> perdus++;
                case CASH_OUT -> cashOut++;
                case REMBOURSE -> rembourses++;
                case EN_COURS, ANNULE -> throw new IllegalArgumentException("Ticket hors périmètre : " + t.statut());
            }
            if (t.freebet()) {
                throw new IllegalArgumentException("Un freebet n'entre pas dans un bilan");
            }
            mises = mises.add(t.mise());
            gain = gain.add(t.gainNet());
        }
        mises = Montants.euros(mises);
        gain = Montants.euros(gain);
        return new LigneTickets(cle, tickets.size(), gagnes, perdus, cashOut, rembourses, mises, gain,
                Ratios.ratio(gain, mises), Ratios.ratio(gagnes, (long) gagnes + perdus + cashOut));
    }
}
