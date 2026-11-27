package fr.tclrcc.bankroll.importjournal;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import fr.tclrcc.bankroll.commun.api.ConflitMetierException;
import fr.tclrcc.bankroll.commun.api.ServiceExterneException;
import fr.tclrcc.bankroll.importjournal.domaine.AnalyseJournal;
import fr.tclrcc.bankroll.importjournal.domaine.BilanImport;
import fr.tclrcc.bankroll.importjournal.domaine.Declencheur;
import fr.tclrcc.bankroll.importjournal.domaine.PropositionAvecCle;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.PropositionRepository;
import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import fr.tclrcc.bankroll.ticket.Selection;
import fr.tclrcc.bankroll.ticket.Ticket;
import fr.tclrcc.bankroll.ticket.TicketRepository;

/**
 * Import du journal Google Sheets (SPEC §7) : lecture, upsert par clé stable, absence → {@code vueAuDernierImport =
 * false}, report des résultats G/P/R vers les sélections liées. L'écriture en base est une seule transaction (avec le
 * rapport) ; la lecture réseau se fait avant, hors transaction.
 */
@Service
class ImportJournalService {

    /** Rapports conservés : l'import planifié en produit 32 par jour. */
    static final int RAPPORTS_CONSERVES = 100;
    private static final Logger LOG = LoggerFactory.getLogger(ImportJournalService.class);

    private final JournalSheetsClient client;
    private final PropositionRepository propositions;
    private final TicketRepository tickets;
    private final RapportImportRepository rapports;
    private final TransactionTemplate transaction;
    private final Clock horloge;
    private final ReentrantLock verrou = new ReentrantLock();

    ImportJournalService(JournalSheetsClient client, PropositionRepository propositions, TicketRepository tickets,
            RapportImportRepository rapports, PlatformTransactionManager transactions, Clock horloge) {
        this.client = client;
        this.propositions = propositions;
        this.tickets = tickets;
        this.rapports = rapports;
        this.transaction = new TransactionTemplate(transactions);
        this.horloge = horloge;
    }

    /** Ce qui manque pour importer (ID du Sheets, fichier du compte de service) ; vide si tout est configuré. */
    Optional<String> configurationManquante() {
        return client.configurationManquante();
    }

    /**
     * Lance un import. Un échec de lecture ou d'analyse est enregistré dans un rapport {@code succes = false} puis
     * relancé ; un import déjà en cours donne un conflit.
     */
    RapportImportDto importer(Declencheur declencheur) {
        client.configurationManquante().ifPresent(manque -> {
            throw new ConflitMetierException("import-non-configure", "Import non configuré", manque);
        });
        if (!verrou.tryLock()) {
            throw new ConflitMetierException("import-en-cours", "Import déjà en cours",
                    "Un import du journal est déjà en cours, réessaie dans un instant.");
        }
        try {
            Instant maintenant = horloge.instant();
            AnalyseJournal analyse;
            try {
                analyse = AnalyseJournal.analyser(client.lirePlage());
                if (analyse.lues() == 0) {
                    throw new ServiceExterneException("Le journal ne contient aucune ligne (plage A2:AE) : "
                            + "rien n'a été modifié.");
                }
            } catch (ServiceExterneException e) {
                enregistrerEchec(maintenant, declencheur, e.getMessage());
                throw e;
            }
            return transaction.execute(status -> {
                BilanImport bilan = appliquer(analyse, maintenant);
                RapportImport rapport = rapports.save(RapportImport.reussi(maintenant, declencheur, bilan));
                purger();
                return RapportImportDto.de(rapport);
            });
        } finally {
            verrou.unlock();
        }
    }

    @Transactional(readOnly = true)
    Optional<RapportImportDto> dernier() {
        return rapports.findFirstByOrderByIdDesc().map(RapportImportDto::de);
    }

    private void enregistrerEchec(Instant maintenant, Declencheur declencheur, String erreur) {
        transaction.executeWithoutResult(status -> {
            rapports.save(RapportImport.echec(maintenant, declencheur, erreur));
            purger();
        });
    }

    private void purger() {
        List<Long> ids = rapports.idsDuPlusRecentAuPlusAncien();
        if (ids.size() > RAPPORTS_CONSERVES) {
            rapports.deleteAllById(ids.subList(RAPPORTS_CONSERVES, ids.size()));
        }
    }

    /** Upsert, absences et report des résultats ; à appeler dans une transaction. */
    BilanImport appliquer(AnalyseJournal analyse, Instant maintenant) {
        Map<String, Proposition> existantes = new HashMap<>();
        propositions.findAll().forEach(p -> existantes.put(p.getCleStable(), p));

        Set<String> vues = new HashSet<>();
        Map<Proposition, ResultatProposition> resultatsChanges = new LinkedHashMap<>();
        int creees = 0;
        int misesAJour = 0;
        int inchangees = 0;
        for (PropositionAvecCle ligne : analyse.propositions()) {
            PropositionLue lue = ligne.proposition();
            vues.add(ligne.cleStable());
            Proposition existante = existantes.get(ligne.cleStable());
            if (existante == null) {
                propositions.save(new Proposition(ligne.cleStable(), lue, maintenant));
                creees++;
            } else if (existante.contenuDiffere(lue) || !existante.isVueAuDernierImport()) {
                boolean resultatChange = existante.getResultat() != lue.resultat();
                existante.mettreAJour(lue, maintenant);
                if (resultatChange) {
                    resultatsChanges.put(existante, lue.resultat());
                }
                misesAJour++;
            } else {
                existante.deplacer(lue.ligneSource());
                inchangees++;
            }
        }

        int devenuesAbsentes = 0;
        for (Proposition existante : existantes.values()) {
            if (existante.isVueAuDernierImport() && !vues.contains(existante.getCleStable())) {
                // Jamais supprimée : une sélection peut y être liée (SPEC §7).
                existante.setVueAuDernierImport(false);
                devenuesAbsentes++;
            }
        }

        int reportes = reporterLesResultats(resultatsChanges);
        return new BilanImport(analyse.lues(), creees, misesAJour, inchangees, devenuesAbsentes, reportes,
                analyse.ignorees());
    }

    /**
     * Applique le nouveau résultat des propositions aux sélections liées (règle de {@code ReportResultat}) puis
     * recalcule les tickets touchés.
     *
     * @return nombre de sélections modifiées
     */
    private int reporterLesResultats(Map<Proposition, ResultatProposition> changes) {
        Map<Long, ResultatProposition> parId = new HashMap<>();
        changes.forEach((proposition, resultat) -> {
            if (resultat != ResultatProposition.EN_ATTENTE) { // cellule vidée : ne modifie rien
                parId.put(proposition.getId(), resultat);
            }
        });
        if (parId.isEmpty()) {
            return 0;
        }
        int modifiees = 0;
        for (Ticket ticket : tickets.findAvecSelectionsLieesA(parId.keySet())) {
            boolean touche = false;
            for (Selection selection : ticket.getSelections()) {
                if (selection.estLiee() && parId.containsKey(selection.getProposition().getId())
                        && selection.appliquerResultatImporte(parId.get(selection.getProposition().getId()))) {
                    modifiees++;
                    touche = true;
                }
            }
            if (touche) {
                ticket.recalculer();
                LOG.debug("Ticket {} recalculé après report de résultat", ticket.getId());
            }
        }
        return modifiees;
    }
}
