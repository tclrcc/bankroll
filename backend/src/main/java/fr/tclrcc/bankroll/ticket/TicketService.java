package fr.tclrcc.bankroll.ticket;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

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
import fr.tclrcc.bankroll.commun.domaine.Montants;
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
    TicketEnregistreDto creer(TicketRequetes.Creation requete) {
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
        return new TicketEnregistreDto(TicketDto.de(enregistre), avertissements.stream().map(DepassementDto::de).toList());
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

    /**
     * Modifie le ticket et, si elles sont fournies, ses sélections ; journée de jeu, statut, gain net et origine sont
     * recalculés. Le cadre de mise est revérifié quand la mise augmente, que la journée de jeu change ou que le
     * ticket cesse d'être freebet (SPEC §6), le ticket lui-même exclu des existants. Les avertissements non bloquants
     * (mise &gt; 5 unités) sont renvoyés dans tous les cas, comme à la création. Un ticket réglé reste modifiable.
     */
    @Transactional
    TicketEnregistreDto modifier(Long id, TicketRequetes.Modification requete) {
        Ticket ticket = charger(id);
        CategorieTicket categorie = categories.findById(requete.categorieId()).orElseThrow(
                () -> new RequeteInvalideException("Catégorie " + requete.categorieId() + " inconnue."));

        // Vérification avant toute mutation : les lectures du contrôle ne doivent pas voir un état intermédiaire.
        Decision.Autorisee decision = null;
        List<Depassement> avertissements = List.of();
        LocalDate nouvelleJournee = JourneeDeJeu.de(requete.datePose());
        BigDecimal nouvelleMise = Montants.euros(requete.mise());
        boolean recontrole = !requete.freebet() && (ticket.isFreebet()
                || nouvelleMise.compareTo(ticket.getMise()) > 0
                || !nouvelleJournee.equals(ticket.getJourneeJeu()));
        Parametres p = parametres.charger().orElse(null);
        if (p != null) {
            List<Depassement> depassements = CadreDeMise.verifierTicket(p.limites(), bankroll.unite(p, nouvelleJournee),
                    new NouvelleMise(nouvelleJournee, nouvelleMise, requete.freebet()),
                    bankroll.ticketsDomaineSauf(id));
            if (recontrole) {
                switch (CadreDeMise.decider(depassements, requete.depassementAccepte(),
                        requete.motifDepassement())) {
                    case Decision.Refusee refusee -> throw new DepassementRefuseException(refusee.bloquants());
                    case Decision.Autorisee autorisee -> {
                        decision = autorisee;
                        avertissements = autorisee.avertissements();
                    }
                }
            } else {
                // Pas de revérification des limites bloquantes, mais l'avertissement reste informatif.
                avertissements = depassements.stream().filter(d -> !d.bloquant()).toList();
            }
        }

        ticket.setDatePose(requete.datePose());
        ticket.setCategorie(categorie);
        ticket.setMise(requete.mise());
        ticket.setFreebet(requete.freebet());
        ticket.setCoteFinale(requete.coteFinale());
        ticket.setBoost(requete.boost());
        ticket.setRessenti(requete.ressenti());
        ticket.setNote(requete.note());
        if (decision != null && decision.depassementLimite()) {
            ticket.accepterDepassement(decision.motif());
        }
        if (requete.selections() != null) {
            ticket.remplacerSelections(selectionsModifiees(ticket, requete.selections()));
        }
        ticket.recalculer();
        return new TicketEnregistreDto(TicketDto.de(tickets.saveAndFlush(ticket)),
                avertissements.stream().map(DepassementDto::de).toList());
    }

    private List<Selection> selectionsModifiees(Ticket ticket, List<TicketRequetes.SelectionModifiee> demandees) {
        Map<Long, Selection> existantes = new HashMap<>();
        ticket.getSelections().forEach(s -> existantes.put(s.getId(), s));
        List<Selection> resultat = new ArrayList<>();
        for (TicketRequetes.SelectionModifiee m : demandees) {
            if (m.id() == null) {
                resultat.add(nouvelleSelection(m.propositionId(), m.sport(), m.competition(), m.match(), m.marche(),
                        m.choix(), m.cote(), m.famille(), m.dateMatch(), m.remplacant()));
                continue;
            }
            Selection selection = existantes.get(m.id());
            if (selection == null) {
                throw new RequeteInvalideException("La sélection " + m.id() + " n'appartient pas au ticket.");
            }
            if (m.propositionId() != null
                    && (selection.getProposition() == null || !m.propositionId().equals(selection.getProposition().getId()))) {
                throw new RequeteInvalideException("Le lien à une proposition ne se change pas : supprime la sélection "
                        + m.id() + " et ajoute-en une nouvelle.");
            }
            selection.corriger(m.sport(), m.competition(), blancEnNull(m.match()), blancEnNull(m.marche()),
                    blancEnNull(m.choix()), m.cote(), m.famille(), m.dateMatch());
            if (m.remplacant() != null) {
                selection.definirRemplacant(m.remplacant());
            }
            resultat.add(selection);
        }
        if (new HashSet<>(resultat).size() != resultat.size()) {
            throw new RequeteInvalideException("Une sélection est listée plusieurs fois.");
        }
        return resultat;
    }

    private static String blancEnNull(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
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
        return nouvelleSelection(s.propositionId(), s.sport(), s.competition(), s.match(), s.marche(), s.choix(),
                s.cote(), s.famille(), s.dateMatch(), s.remplacant());
    }

    /**
     * Sélection liée (snapshot de la proposition, SPEC §4.4) ou perso. Si la proposition est déjà G/P/R, le résultat
     * est reporté tout de suite avec {@code resultatImporte = true} (SPEC §7). La cote enregistrée est celle
     * réellement prise ({@code cote}), à défaut celle du journal, qui reste en snapshot dans {@code coteProposee}.
     */
    private Selection nouvelleSelection(Long propositionId, String sport, String competition, String match,
            String marche, String choix, BigDecimal cote, String famille, Instant dateMatch, Boolean remplacant) {
        Selection selection;
        if (propositionId != null) {
            Proposition proposition = propositions.findById(propositionId).orElseThrow(
                    () -> new RequeteInvalideException("Proposition " + propositionId + " inconnue."));
            BigDecimal coteRetenue = cote != null ? cote : proposition.getCote();
            if (coteRetenue == null) {
                throw new RequeteInvalideException(
                        "La proposition " + propositionId + " n'a pas de cote : renseigne la cote.");
            }
            selection = Selection.depuisProposition(proposition, coteRetenue);
            selection.appliquerResultatImporte(proposition.getResultat());
        } else {
            List<String> manquants = new ArrayList<>();
            if (vide(match)) {
                manquants.add("match");
            }
            if (vide(marche)) {
                manquants.add("marche");
            }
            if (vide(choix)) {
                manquants.add("choix");
            }
            if (cote == null) {
                manquants.add("cote");
            }
            if (!manquants.isEmpty()) {
                throw new RequeteInvalideException(
                        "Sélection perso : champs requis manquants : " + String.join(", ", manquants) + ".");
            }
            selection = new Selection(sport, competition, match.strip(), marche.strip(), choix.strip(), cote);
            selection.setFamille(famille);
        }
        selection.setDateMatch(dateMatch);
        if (Boolean.TRUE.equals(remplacant)) {
            selection.definirRemplacant(true);
        }
        return selection;
    }

    private static boolean vide(String texte) {
        return texte == null || texte.isBlank();
    }
}
