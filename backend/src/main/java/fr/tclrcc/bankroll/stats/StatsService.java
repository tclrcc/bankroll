package fr.tclrcc.bankroll.stats;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.bankroll.BankrollService;
import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;
import fr.tclrcc.bankroll.commun.api.RequeteInvalideException;
import fr.tclrcc.bankroll.parametres.Parametres;
import fr.tclrcc.bankroll.parametres.ParametresService;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.PropositionRepository;
import fr.tclrcc.bankroll.stats.domaine.CalculStats;
import fr.tclrcc.bankroll.stats.domaine.DonneesStats;
import fr.tclrcc.bankroll.stats.domaine.PropositionStat;
import fr.tclrcc.bankroll.stats.domaine.SelectionStat;
import fr.tclrcc.bankroll.stats.domaine.Statistiques;
import fr.tclrcc.bankroll.stats.domaine.TicketStat;
import fr.tclrcc.bankroll.ticket.Selection;
import fr.tclrcc.bankroll.ticket.Ticket;
import fr.tclrcc.bankroll.ticket.TicketRepository;

/** Charge les données persistées et délègue tous les calculs au domaine ({@link CalculStats}). */
@Service
class StatsService {

    /** Bornes larges pour la requête des propositions quand la période est ouverte. */
    private static final LocalDate DEBUT_DES_TEMPS = LocalDate.of(1900, 1, 1);
    private static final LocalDate FIN_DES_TEMPS = LocalDate.of(9999, 12, 31);

    private final TicketRepository tickets;
    private final PropositionRepository propositions;
    private final ParametresService parametres;
    private final BankrollService bankroll;

    StatsService(TicketRepository tickets, PropositionRepository propositions, ParametresService parametres,
            BankrollService bankroll) {
        this.tickets = tickets;
        this.propositions = propositions;
        this.parametres = parametres;
        this.bankroll = bankroll;
    }

    @Transactional(readOnly = true)
    Statistiques calculer(LocalDate du, LocalDate au) {
        if (du != null && au != null && du.isAfter(au)) {
            throw new RequeteInvalideException("La période est à l'envers : du (" + du + ") est après au (" + au + ").");
        }
        Parametres p = parametres.exiger();
        List<Ticket> entites = tickets.findAllAvecSelections();
        List<TicketBankroll> ticketsBankroll = entites.stream().map(Ticket::versBankroll).toList();
        List<MouvementBankroll> mouvements = bankroll.mouvementsDomaine();
        List<PropositionStat> principales = propositions
                .findByDateBetweenAndVueAuDernierImportTrueOrderByDateAscLigneSourceAscIdAsc(
                        du != null ? du : DEBUT_DES_TEMPS, au != null ? au : FIN_DES_TEMPS)
                .stream().map(StatsService::versStat).toList();
        return CalculStats.calculer(new DonneesStats(p.getCapitalInitial(), p.getDateDebut(), mouvements, ticketsBankroll,
                entites.stream().map(StatsService::versStat).toList(), principales,
                bankroll.uniteParJournee(p, mouvements, ticketsBankroll)), du, au);
    }

    private static TicketStat versStat(Ticket t) {
        return new TicketStat(t.getJourneeJeu(), t.getStatut(), t.getMise(), t.isFreebet(), t.getGainNet(),
                t.getCategorie().getLibelle(), t.getCategorie().getOrdre(), t.getOrigine(), t.getRessenti(),
                t.getSelections().stream().map(StatsService::versStat).toList());
    }

    private static SelectionStat versStat(Selection s) {
        return new SelectionStat(s.getSport(), s.getFamille(), s.getMarche(), s.getResultat(), s.estLiee(),
                s.getStatutProposition(), s.getNiveauPari(), s.getVersionSkill(), s.isRemplacant());
    }

    private static PropositionStat versStat(Proposition p) {
        return new PropositionStat(p.getDate(), p.getStatutProposition(), p.getCote(), p.getResultat());
    }
}
