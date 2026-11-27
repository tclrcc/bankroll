package fr.tclrcc.bankroll.importjournal;

import java.time.LocalTime;

import org.springframework.boot.context.properties.ConfigurationProperties;

import fr.tclrcc.bankroll.importjournal.domaine.FenetreHoraire;

/**
 * Configuration de l'import du journal (SPEC §7), alimentée par {@code JOURNAL_SHEET_ID}, {@code JOURNAL_SHEET_TAB},
 * {@code JOURNAL_SA_FILE} (défaut {@code /run/secrets/google-sa.json}) et {@code JOURNAL_SYNC_*}.
 *
 * @param sheetsBaseUrl racine de l'API Sheets (surchargée uniquement par les tests)
 */
@ConfigurationProperties("app.journal")
public record JournalProperties(String sheetId, String tab, String credentialsFile, String sheetsBaseUrl,
        Sync sync) {

    /**
     * Tâche planifiée : {@code cron} se déclenche toutes les 30 min, la fenêtre {@code debut} → {@code fin} (qui peut
     * passer minuit) filtre les heures.
     */
    public record Sync(boolean enabled, String cron, LocalTime debut, LocalTime fin) {

        public FenetreHoraire fenetre() {
            return new FenetreHoraire(debut, fin);
        }
    }

    public JournalProperties {
        tab = tab == null || tab.isBlank() ? "Journal" : tab.strip();
        sheetId = sheetId == null ? "" : sheetId.strip();
    }
}
