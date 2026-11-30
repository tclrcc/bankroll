package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;
import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * Cadre de mise et alertes (SPEC §6). Les freebets ne comptent ni dans le plafond soirée ni dans le stop-loss.
 */
public final class CadreDeMise {

    private static final BigDecimal CINQ = new BigDecimal("5");

    private CadreDeMise() {
    }

    /**
     * Règles applicables à un nouveau ticket : plafond soirée, stop-loss hebdo et mensuel (bloquants),
     * mise &gt; 5 unités (avertissement).
     *
     * @param unite    unité du mois (null ou 0 : pas d'avertissement)
     * @param existants tickets déjà enregistrés (au moins ceux du mois de la journée de jeu)
     */
    public static List<Depassement> verifierTicket(LimitesMise limites, BigDecimal unite, NouvelleMise nouvelle,
            List<TicketBankroll> existants) {
        Objects.requireNonNull(limites, "limites");
        Objects.requireNonNull(nouvelle, "nouvelle");
        List<Depassement> depassements = new ArrayList<>();
        if (!nouvelle.freebet()) {
            if (limites.plafondSoiree() != null) {
                BigDecimal total = misesDeLaJournee(existants, nouvelle.journeeJeu()).add(Montants.euros(nouvelle.mise()));
                if (total.compareTo(limites.plafondSoiree()) > 0) {
                    depassements.add(new Depassement(TypeDepassement.PLAFOND_SOIREE, limites.plafondSoiree(), total));
                }
            }
            depassements.addAll(stopLossAtteints(limites, nouvelle.journeeJeu(), existants));
        }
        if (unite != null && unite.signum() > 0) {
            BigDecimal seuil = Montants.euros(unite.multiply(CINQ));
            if (nouvelle.mise().compareTo(seuil) > 0) {
                depassements.add(new Depassement(TypeDepassement.MISE_SUPERIEURE_5_UNITES, seuil,
                        Montants.euros(nouvelle.mise())));
            }
        }
        return List.copyOf(depassements);
    }

    /**
     * Σ mises non freebet de la journée de jeu. Les tickets ANNULE (annulés chez Betclic, aucune somme engagée) sont
     * exclus ; les REMBOURSE restent comptés.
     */
    public static BigDecimal misesDeLaJournee(List<TicketBankroll> tickets, LocalDate journee) {
        return Montants.somme(tickets.stream()
                .filter(t -> !t.freebet() && t.statut() != StatutTicket.ANNULE && t.journeeJeu().equals(journee))
                .map(TicketBankroll::mise)
                .toList());
    }

    /**
     * Ce qu'il reste à miser sur la journée de jeu avant le plafond soirée : {@code plafond − Σ mises non freebet non
     * annulées} (voir {@link #misesDeLaJournee}). Négatif si le plafond est déjà dépassé ; null sans plafond.
     */
    public static BigDecimal resteSoiree(LimitesMise limites, List<TicketBankroll> tickets, LocalDate journee) {
        Objects.requireNonNull(limites, "limites");
        if (limites.plafondSoiree() == null) {
            return null;
        }
        return Montants.euros(limites.plafondSoiree().subtract(misesDeLaJournee(tickets, journee)));
    }

    /**
     * Stop-loss atteints pour la semaine (lundi → dimanche, en journées de jeu) et le mois calendaire contenant
     * {@code journee} : perte nette de la période ≥ seuil. Sert aussi au bandeau permanent de l'accueil.
     */
    public static List<Depassement> stopLossAtteints(LimitesMise limites, LocalDate journee,
            List<TicketBankroll> tickets) {
        List<Depassement> atteints = new ArrayList<>();
        if (limites.stopLossHebdo() != null) {
            LocalDate lundi = JourneeDeJeu.lundiDeLaSemaine(journee);
            BigDecimal perte = perteNette(tickets, lundi, lundi.plusDays(6));
            if (perte.compareTo(limites.stopLossHebdo()) >= 0) {
                atteints.add(new Depassement(TypeDepassement.STOP_LOSS_HEBDO, limites.stopLossHebdo(), perte));
            }
        }
        if (limites.stopLossMensuel() != null) {
            YearMonth mois = YearMonth.from(journee);
            BigDecimal perte = perteNette(tickets, mois.atDay(1), mois.atEndOfMonth());
            if (perte.compareTo(limites.stopLossMensuel()) >= 0) {
                atteints.add(new Depassement(TypeDepassement.STOP_LOSS_MENSUEL, limites.stopLossMensuel(), perte));
            }
        }
        return List.copyOf(atteints);
    }

    /**
     * Perte nette sur [du, au] (journées de jeu incluses) : {@code −Σ gainNet} des tickets réglés non freebet.
     * Négative si la période est bénéficiaire.
     */
    public static BigDecimal perteNette(List<TicketBankroll> tickets, LocalDate du, LocalDate au) {
        return Montants.somme(tickets.stream()
                .filter(t -> t.estRegle() && !t.freebet())
                .filter(t -> !t.journeeJeu().isBefore(du) && !t.journeeJeu().isAfter(au))
                .map(TicketBankroll::gainNet)
                .toList()).negate();
    }

    /** Budget dépôts : {@code Σ DEPOT du mois calendaire + nouveau dépôt > budgetDepotMensuel}. */
    public static List<Depassement> verifierDepot(LimitesMise limites, LocalDate date, BigDecimal montant,
            List<MouvementBankroll> mouvements) {
        Objects.requireNonNull(limites, "limites");
        if (limites.budgetDepotMensuel() == null) {
            return List.of();
        }
        YearMonth mois = YearMonth.from(date);
        BigDecimal total = Montants.somme(mouvements.stream()
                .filter(m -> m.type() == TypeMouvement.DEPOT && YearMonth.from(m.date()).equals(mois))
                .map(MouvementBankroll::montant)
                .toList()).add(Montants.euros(montant));
        if (total.compareTo(limites.budgetDepotMensuel()) > 0) {
            return List.of(new Depassement(TypeDepassement.BUDGET_DEPOT, limites.budgetDepotMensuel(), total));
        }
        return List.of();
    }

    /**
     * Décide si l'enregistrement est possible. En cas de dépassement bloquant, il faut la case « Je dépasse
     * volontairement ma limite » cochée et un motif non vide ; le ticket est alors marqué {@code depassementLimite}.
     */
    public static Decision decider(List<Depassement> depassements, boolean depassementAccepte, String motif) {
        List<Depassement> bloquants = depassements.stream().filter(Depassement::bloquant).toList();
        List<Depassement> avertissements = depassements.stream().filter(d -> !d.bloquant()).toList();
        if (bloquants.isEmpty()) {
            return new Decision.Autorisee(false, null, avertissements);
        }
        if (!depassementAccepte || motif == null || motif.isBlank()) {
            return new Decision.Refusee(bloquants);
        }
        return new Decision.Autorisee(true, motif.strip(), avertissements);
    }
}
