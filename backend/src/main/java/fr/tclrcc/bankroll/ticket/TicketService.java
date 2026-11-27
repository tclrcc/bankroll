package fr.tclrcc.bankroll.ticket;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.bankroll.BankrollService;
import fr.tclrcc.bankroll.bankroll.DepassementDto;
import fr.tclrcc.bankroll.bankroll.DepassementRefuseException;
import fr.tclrcc.bankroll.bankroll.domaine.CadreDeMise;
import fr.tclrcc.bankroll.bankroll.domaine.Decision;
import fr.tclrcc.bankroll.bankroll.domaine.Depassement;
import fr.tclrcc.bankroll.bankroll.domaine.NouvelleMise;
import fr.tclrcc.bankroll.commun.api.ConflitMetierException;
import fr.tclrcc.bankroll.commun.api.PageDto;
import fr.tclrcc.bankroll.commun.api.RequeteInvalideException;
import fr.tclrcc.bankroll.commun.api.RessourceIntrouvableException;
import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;
import fr.tclrcc.bankroll.parametres.Parametres;
import fr.tclrcc.bankroll.parametres.ParametresService;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.PropositionRepository;
import fr.tclrcc.bankroll.ticket.domaine.CalculCote;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;

@Service
class TicketService {

    private static final int TAILLE_MAX = 100;

    private final TicketRepository tickets;
    private final CategorieTicketRepository categories;
    private final PropositionRepository propositions;
    private final ParametresService parametres;
    private final BankrollService bankroll;
    private final Clock horloge;

    TicketService(TicketRepository tickets, CategorieTicketRepository categories,
            PropositionRepository propositions, ParametresService parametres, BankrollService bankroll,
            Clock horloge) {
        this.tickets = tickets;
        this.categories = categories;
        this.propositions = propositions;
        this.parametres = parametres;
        this.bankroll = bankroll;
        this.horloge = horloge;
    }

    @Transactional
    TicketCreeDto creer(TicketRequetes.Creation requete) {
        Parametres p = parametres.exiger();
        CategorieTicket categorie = categorieActive(requete.categorieId());
        List<Selection> selections = requete.selections().stream().map(this::construireSelection).toList();

        BigDecimal coteFinale = requete.coteFinale() != null
                ? requete.coteFinale()
                : CalculCote.preRemplie(selections.stream().map(Selection::getCote).toList());
        Instant datePose = requete.datePose() != null ? requete.datePose() : horloge.instant();
        Ticket ticket = new Ticket(datePose, categorie, requete.mise(), requete.freebet(), coteFinale);
        ticket.setBoost(requete.boost());
        ticket.setRessenti(requete.ressenti());
        ticket.setNote(requete.note());
        selections.forEach(ticket::ajouterSelection);

        LocalDate journee = ticket.getJourneeJeu();
        List<Depassement> depassements = CadreDeMise.verifierTicket(p.limites(), bankroll.unite(p, journee),
                new NouvelleMise(journee, ticket.getMise(), ticket.isFreebet()), bankroll.ticketsDomaine());
        List<Depassement> avertissements = switch (CadreDeMise.decider(depassements, requete.depassementAccepte(),
                requete.motifDepassement())) {
            case Decision.Refusee refusee -> throw new DepassementRefuseException(refusee.bloquants());
            case Decision.Autorisee autorisee -> {
                if (autorisee.depassementLimite()) {
                    ticket.accepterDepassement(autorisee.motif());
                }
                yield autorisee.avertissements();
            }
        };

        Ticket enregistre = tickets.save(ticket);
        return new TicketCreeDto(TicketDto.de(enregistre), avertissements.stream().map(DepassementDto::de).toList());
    }

    @Transactional(readOnly = true)
    TicketDto lire(Long id) {
        return TicketDto.de(charger(id));
    }

    @Transactional(readOnly = true)
    PageDto<TicketDto> lister(FiltreTickets filtre, int page, int taille) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), TAILLE_MAX),
                Sort.by(Sort.Direction.DESC, "datePose").and(Sort.by(Sort.Direction.DESC, "id")));
        return PageDto.de(tickets.findAll(filtre.specification(), pageable), TicketDto::de);
    }

    /** Modifie les champs du ticket ; la journée de jeu, le statut et le gain net sont recalculés. */
    @Transactional
    TicketDto modifier(Long id, TicketRequetes.Modification requete) {
        Ticket ticket = charger(id);
        ticket.setDatePose(requete.datePose());
        ticket.setCategorie(categories.findById(requete.categorieId()).orElseThrow(
                () -> new RequeteInvalideException("Catégorie " + requete.categorieId() + " inconnue.")));
        ticket.setMise(requete.mise());
        ticket.setFreebet(requete.freebet());
        ticket.setCoteFinale(requete.coteFinale());
        ticket.setBoost(requete.boost());
        ticket.setRessenti(requete.ressenti());
        ticket.setNote(requete.note());
        ticket.recalculer();
        return TicketDto.de(tickets.saveAndFlush(ticket));
    }

    @Transactional
    void supprimer(Long id) {
        tickets.delete(charger(id));
    }

    /** Règle une sélection (saisie manuelle : n'est plus jamais écrasée par l'import, SPEC §7). */
    @Transactional
    TicketDto regler(Long ticketId, Long selectionId, ResultatSelection resultat) {
        Ticket ticket = charger(ticketId);
        Selection selection = ticket.getSelections().stream()
                .filter(s -> s.getId().equals(selectionId))
                .findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Sélection", selectionId));
        selection.modifierResultatManuellement(resultat);
        ticket.recalculer();
        return TicketDto.de(tickets.saveAndFlush(ticket));
    }

    @Transactional
    TicketDto poserCashOut(Long id, BigDecimal montant) {
        Ticket ticket = charger(id);
        ticket.poserCashOut(montant);
        return TicketDto.de(tickets.saveAndFlush(ticket));
    }

    @Transactional
    TicketDto annuler(Long id) {
        Ticket ticket = charger(id);
        ticket.annuler();
        return TicketDto.de(tickets.saveAndFlush(ticket));
    }

    /** Annule un CASH_OUT ou ANNULE posé par erreur : le statut redevient celui des sélections. */
    @Transactional
    TicketDto revenirAuStatutDerive(Long id) {
        Ticket ticket = charger(id);
        if (!ticket.getStatut().estManuel()) {
            throw new ConflitMetierException("statut-non-manuel", "Statut déjà dérivé",
                    "Le ticket est " + ticket.getStatut() + " : seul un CASH_OUT ou un ANNULE posé à la main peut être annulé.");
        }
        ticket.revenirAuStatutDerive();
        return TicketDto.de(tickets.saveAndFlush(ticket));
    }

    /** Montant réellement crédité par Betclic ; seulement pour un ticket GAGNE ou REMBOURSE (SPEC §5.1). */
    @Transactional
    TicketDto saisirGainCredite(Long id, BigDecimal gainCredite) {
        Ticket ticket = charger(id);
        if (gainCredite != null && !ticket.getStatut().accepteGainCredite()) {
            throw new ConflitMetierException("gain-credite-non-applicable", "Gain crédité non applicable",
                    "Le gain crédité ne se saisit que sur un ticket GAGNE ou REMBOURSE (statut actuel : "
                            + ticket.getStatut() + ").");
        }
        ticket.setGainCredite(gainCredite);
        ticket.recalculer();
        return TicketDto.de(tickets.saveAndFlush(ticket));
    }

    private Ticket charger(Long id) {
        return tickets.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Ticket", id));
    }

    private CategorieTicket categorieActive(Long id) {
        CategorieTicket categorie = categories.findById(id)
                .orElseThrow(() -> new RequeteInvalideException("Catégorie " + id + " inconnue."));
        if (!categorie.isActive()) {
            throw new ConflitMetierException("categorie-inactive", "Catégorie désactivée",
                    "La catégorie « " + categorie.getLibelle() + " » est désactivée.");
        }
        return categorie;
    }

    private Selection construireSelection(TicketRequetes.Selection s) {
        Selection selection;
        if (s.propositionId() != null) {
            Proposition proposition = propositions.findById(s.propositionId()).orElseThrow(
                    () -> new RequeteInvalideException("Proposition " + s.propositionId() + " inconnue."));
            BigDecimal cote = s.cote() != null ? s.cote() : proposition.getCote();
            if (cote == null) {
                throw new RequeteInvalideException(
                        "La proposition " + s.propositionId() + " n'a pas de cote : renseigne la cote.");
            }
            selection = Selection.depuisProposition(proposition, cote);
        } else {
            List<String> manquants = new ArrayList<>();
            if (vide(s.match())) {
                manquants.add("match");
            }
            if (vide(s.marche())) {
                manquants.add("marche");
            }
            if (vide(s.choix())) {
                manquants.add("choix");
            }
            if (s.cote() == null) {
                manquants.add("cote");
            }
            if (!manquants.isEmpty()) {
                throw new RequeteInvalideException(
                        "Sélection perso : champs requis manquants : " + String.join(", ", manquants) + ".");
            }
            selection = new Selection(s.sport(), s.competition(), s.match().strip(), s.marche().strip(),
                    s.choix().strip(), s.cote());
            selection.setFamille(s.famille());
        }
        selection.setDateMatch(s.dateMatch());
        return selection;
    }

    private static boolean vide(String texte) {
        return texte == null || texte.isBlank();
    }
}
