package fr.tclrcc.bankroll.importjournal;

import java.time.Clock;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import fr.tclrcc.bankroll.commun.domaine.Fuseau;
import fr.tclrcc.bankroll.importjournal.domaine.Declencheur;

/**
 * Import planifié (SPEC §7) : le cron ({@code JOURNAL_SYNC_CRON}, défaut toutes les 30 min) se déclenche, l'import ne
 * part que dans la fenêtre horaire {@code JOURNAL_SYNC_DEBUT} → {@code JOURNAL_SYNC_FIN} (défaut 10:00 → 01:00,
 * Europe/Paris). Désactivable avec {@code JOURNAL_SYNC_ENABLED=false}. Un journal non configuré est ignoré en silence.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "app.journal.sync", name = "enabled", havingValue = "true", matchIfMissing = true)
class ImportPlanifie {

    private static final Logger LOG = LoggerFactory.getLogger(ImportPlanifie.class);

    private final ImportJournalService service;
    private final JournalProperties proprietes;
    private final Clock horloge;

    ImportPlanifie(ImportJournalService service, JournalProperties proprietes, Clock horloge) {
        this.service = service;
        this.proprietes = proprietes;
        this.horloge = horloge;
    }

    @Scheduled(cron = "${app.journal.sync.cron}", zone = "Europe/Paris")
    void lancer() {
        // Le cron se déclenche quelques ms après l'heure pile (01:00:00.003) : on compare à la minute, sinon la borne
        // de fin (incluse) serait toujours manquée.
        LocalTime heure = LocalTime.ofInstant(horloge.instant(), Fuseau.PARIS).truncatedTo(ChronoUnit.MINUTES);
        if (!proprietes.sync().fenetre().contient(heure)) {
            return;
        }
        if (service.configurationManquante().isPresent()) {
            LOG.debug("Import planifié ignoré : journal non configuré");
            return;
        }
        try {
            RapportImportDto rapport = service.importer(Declencheur.PLANIFIE);
            LOG.info("Import du journal : {} lues, {} créées, {} mises à jour, {} ignorées, {} résultats reportés",
                    rapport.lues(), rapport.creees(), rapport.misesAJour(), rapport.ignorees(),
                    rapport.resultatsReportes());
        } catch (RuntimeException e) {
            // Le rapport d'échec est déjà enregistré ; le message ne contient aucun secret.
            LOG.warn("Import du journal en échec : {}", e.getMessage());
        }
    }
}
