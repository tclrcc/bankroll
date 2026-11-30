package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.bankroll.domaine.CadreDeMise;
import fr.tclrcc.bankroll.bankroll.domaine.CalculBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.Depassement;
import fr.tclrcc.bankroll.bankroll.domaine.EtatBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TypeDepassement;
import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;
import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.parametres.Parametres;
import fr.tclrcc.bankroll.parametres.ParametresRepository;
import fr.tclrcc.bankroll.ticket.Ticket;
import fr.tclrcc.bankroll.ticket.TicketRepository;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/** Assemble les données persistées et délègue tous les calculs au domaine ({@link CalculBankroll}, {@link CadreDeMise}). */
@Service
public class BankrollService {

    private final ParametresRepository parametres;
    private final MouvementRepository mouvements;
    private final TicketRepository tickets;
    private final Clock horloge;

    BankrollService(ParametresRepository parametres, MouvementRepository mouvements, TicketRepository tickets,
            Clock horloge) {
        this.parametres = parametres;
        this.mouvements = mouvements;
        this.tickets = tickets;
        this.horloge = horloge;
    }

    /** Unité du mois de la journée de jeu : fixe, ou % de la bankroll au 1er du mois (SPEC §5.5). */
    @Transactional(readOnly = true)
    public BigDecimal unite(Parametres p, LocalDate journee) {
        return unite(p, journee, mouvementsDomaine(), ticketsDomaine());
    }

    private BigDecimal unite(Parametres p, LocalDate journee, List<MouvementBankroll> mvts,
            List<TicketBankroll> tkts) {
        BigDecimal debutMois = CalculBankroll.bankrollAvant(JourneeDeJeu.premierDuMois(journee),
                p.getCapitalInitial(), mvts, tkts);
        return CalculBankroll.unite(p.getModeUnite(), p.getValeurUnite(), debutMois);
    }

    /** Unité à une journée donnée (celle de son mois), calculée une seule fois par mois : pour les statistiques. */
    public Function<LocalDate, BigDecimal> uniteParJournee(Parametres p, List<MouvementBankroll> mvts,
            List<TicketBankroll> tkts) {
        Map<YearMonth, BigDecimal> memo = new HashMap<>();
        return journee -> memo.computeIfAbsent(YearMonth.from(journee), mois -> unite(p, journee, mvts, tkts));
    }

    @Transactional(readOnly = true)
    public List<TicketBankroll> ticketsDomaine() {
        return tickets.findAll().stream().map(Ticket::versBankroll).toList();
    }

    /** Comme {@link #ticketsDomaine()} sans le ticket modifié (revérification du cadre de mise). */
    @Transactional(readOnly = true)
    public List<TicketBankroll> ticketsDomaineSauf(Long ticketId) {
        return tickets.findAll().stream().filter(t -> !t.getId().equals(ticketId)).map(Ticket::versBankroll).toList();
    }

    @Transactional(readOnly = true)
    public List<MouvementBankroll> mouvementsDomaine() {
        return mouvements.findAll().stream().map(Mouvement::versDomaine).toList();
    }

    @Transactional(readOnly = true)
    public ResumeReponse resume() {
        Parametres p = parametres.charger().orElse(null);
        if (p == null) {
            return new ResumeReponse.NonConfigure();
        }
        List<MouvementBankroll> mvts = mouvementsDomaine();
        List<Ticket> entites = tickets.findAll();
        List<TicketBankroll> tkts = entites.stream().map(Ticket::versBankroll).toList();
        LocalDate journee = JourneeDeJeu.de(horloge.instant());
        EtatBankroll etat = CalculBankroll.etat(p.getCapitalInitial(), mvts, tkts);

        LocalDate lundi = JourneeDeJeu.lundiDeLaSemaine(journee);
        YearMonth mois = YearMonth.from(journee);
        List<ResumeReponse.Alerte> alertes = CadreDeMise.stopLossAtteints(p.limites(), journee, tkts).stream()
                .map(d -> new ResumeReponse.Alerte(DepassementDto.de(d), finDePeriode(d, lundi, mois)))
                .toList();
        // Dépassements du mois (SPEC §6) : tickets (par journée de jeu) et dépôts au-delà du budget (par date).
        long depassements = entites.stream()
                .filter(t -> t.isDepassementLimite() && YearMonth.from(t.getJourneeJeu()).equals(mois))
                .count()
                + mouvements.countByDepassementLimiteTrueAndDateBetween(mois.atDay(1), mois.atEndOfMonth());
        long aRegler = entites.stream().filter(t -> t.getStatut() == StatutTicket.EN_COURS).count();

        return new ResumeReponse.Configure(true, journee, etat.courante(), etat.disponible(), etat.misesEngagees(),
                etat.soldeFreebet(), unite(p, journee, mvts, tkts),
                bilan(tkts, journee, journee),
                bilan(tkts, lundi, lundi.plusDays(6)),
                bilan(tkts, mois.atDay(1), mois.atEndOfMonth()),
                aRegler, depassements, alertes, CadreDeMise.resteSoiree(p.limites(), tkts, journee));
    }

    private static LocalDate finDePeriode(Depassement d, LocalDate lundi, YearMonth mois) {
        return d.type() == TypeDepassement.STOP_LOSS_HEBDO ? lundi.plusDays(6) : mois.atEndOfMonth();
    }

    /** Σ gainNet des tickets réglés de la période (freebets compris, comme dans la bankroll). */
    private static ResumeReponse.Bilan bilan(List<TicketBankroll> tkts, LocalDate du, LocalDate au) {
        List<TicketBankroll> reglesPeriode = tkts.stream()
                .filter(t -> t.estRegle() && !t.journeeJeu().isBefore(du) && !t.journeeJeu().isAfter(au))
                .toList();
        return new ResumeReponse.Bilan(du, au,
                Montants.somme(reglesPeriode.stream().map(TicketBankroll::gainNet).toList()), reglesPeriode.size());
    }
}
