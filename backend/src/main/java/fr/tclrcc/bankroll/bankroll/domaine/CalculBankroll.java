package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.parametres.domaine.ModeUnite;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/** Bankroll, disponible, solde freebet et unité (SPEC §5.5). */
public final class CalculBankroll {

    private static final BigDecimal CENT = new BigDecimal("100");
    private static final BigDecimal DEUX = new BigDecimal("2");
    /** Un freebet posé sur un ticket remboursé ou annulé est recrédité par Betclic (SPEC §5.5). */
    private static final Set<StatutTicket> FREEBET_RECREDITE = Set.of(StatutTicket.REMBOURSE, StatutTicket.ANNULE);

    private CalculBankroll() {
    }

    public static EtatBankroll etat(BigDecimal capitalInitial, List<MouvementBankroll> mouvements,
            List<TicketBankroll> tickets) {
        BigDecimal courante = bankrollCourante(capitalInitial, mouvements, tickets);
        BigDecimal engagees = misesEngagees(tickets);
        return new EtatBankroll(courante, engagees, Montants.euros(courante.subtract(engagees)),
                soldeFreebet(mouvements, tickets));
    }

    /** {@code capitalInitial + Σ DEPOT − Σ RETRAIT + Σ AJUSTEMENT + Σ gainNet (tickets réglés)}. */
    public static BigDecimal bankrollCourante(BigDecimal capitalInitial, List<MouvementBankroll> mouvements,
            List<TicketBankroll> tickets) {
        Objects.requireNonNull(capitalInitial, "capitalInitial");
        BigDecimal total = capitalInitial;
        for (MouvementBankroll m : mouvements) {
            total = switch (m.type()) {
                case DEPOT, AJUSTEMENT -> total.add(m.montant());
                case RETRAIT -> total.subtract(m.montant());
                case FREEBET_RECU -> total;
            };
        }
        for (TicketBankroll t : tickets) {
            if (t.estRegle()) {
                total = total.add(t.gainNet());
            }
        }
        return Montants.euros(total);
    }

    /**
     * Bankroll juste avant la journée {@code jour} : mouvements datés avant ce jour et tickets réglés dont la journée de
     * jeu est antérieure. Sert à « la bankroll au 1er du mois » pour l'unité en pourcentage.
     */
    public static BigDecimal bankrollAvant(LocalDate jour, BigDecimal capitalInitial,
            List<MouvementBankroll> mouvements, List<TicketBankroll> tickets) {
        return bankrollCourante(capitalInitial,
                mouvements.stream().filter(m -> m.date().isBefore(jour)).toList(),
                tickets.stream().filter(t -> t.journeeJeu().isBefore(jour)).toList());
    }

    /** {@code Σ mise des tickets EN_COURS non freebet}. */
    public static BigDecimal misesEngagees(List<TicketBankroll> tickets) {
        return Montants.somme(tickets.stream()
                .filter(t -> t.statut() == StatutTicket.EN_COURS && !t.freebet())
                .map(TicketBankroll::mise)
                .toList());
    }

    /** {@code Σ FREEBET_RECU − Σ mise des tickets freebet}, hors tickets REMBOURSE ou ANNULE. */
    public static BigDecimal soldeFreebet(List<MouvementBankroll> mouvements, List<TicketBankroll> tickets) {
        BigDecimal recus = Montants.somme(mouvements.stream()
                .filter(m -> m.type() == TypeMouvement.FREEBET_RECU)
                .map(MouvementBankroll::montant)
                .toList());
        BigDecimal joues = Montants.somme(tickets.stream()
                .filter(t -> t.freebet() && !FREEBET_RECREDITE.contains(t.statut()))
                .map(TicketBankroll::mise)
                .toList());
        return Montants.euros(recus.subtract(joues));
    }

    /**
     * Unité de mise : {@code valeurUnite} en mode FIXE, ou {@code bankrollDebutMois × valeurUnite %} arrondi au 0,50 €
     * le plus proche en mode POURCENTAGE. Jamais négative.
     */
    public static BigDecimal unite(ModeUnite mode, BigDecimal valeurUnite, BigDecimal bankrollDebutMois) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(valeurUnite, "valeurUnite");
        return switch (mode) {
            case FIXE -> Montants.euros(valeurUnite);
            case POURCENTAGE -> {
                Objects.requireNonNull(bankrollDebutMois, "bankrollDebutMois");
                BigDecimal brute = bankrollDebutMois.multiply(valeurUnite).divide(CENT);
                BigDecimal arrondie = arrondiDemiEuro(brute);
                yield arrondie.signum() < 0 ? Montants.ZERO : arrondie;
            }
        };
    }

    /** Multiple de 0,50 € le plus proche, égalité vers le haut (HALF_UP) : 5,10 → 5,00 ; 5,25 → 5,50. */
    public static BigDecimal arrondiDemiEuro(BigDecimal montant) {
        return Montants.euros(montant.multiply(DEUX).setScale(0, Montants.ARRONDI).divide(DEUX));
    }
}
