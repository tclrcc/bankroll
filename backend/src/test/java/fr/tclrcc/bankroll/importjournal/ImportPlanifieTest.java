package fr.tclrcc.bankroll.importjournal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.commun.api.ServiceExterneException;
import fr.tclrcc.bankroll.importjournal.domaine.Declencheur;

class ImportPlanifieTest {

    private final ImportJournalService service = mock(ImportJournalService.class);
    private final JournalProperties proprietes = new JournalProperties("ID", "Journal", "/x", "http://x",
            new JournalProperties.Sync(true, "0 0,30 * * * *", LocalTime.of(10, 0), LocalTime.of(1, 0)));

    private ImportPlanifie a(String heureParisEnUtc) {
        return new ImportPlanifie(service, proprietes,
                Clock.fixed(Instant.parse("2026-11-27T" + heureParisEnUtc + "Z"), ZoneOffset.UTC));
    }

    @Test
    void dansLaFenetreParisLImportPart() {
        when(service.configurationManquante()).thenReturn(Optional.empty());

        a("14:30:00").lancer();   // 15:30 à Paris en hiver

        verify(service).importer(Declencheur.PLANIFIE);
    }

    @Test
    void apresMinuitJusqua1hIncluse() {
        when(service.configurationManquante()).thenReturn(Optional.empty());

        a("23:30:00").lancer();   // 00:30
        a("00:00:00").lancer();   // 01:00

        verify(service, org.mockito.Mockito.times(2)).importer(Declencheur.PLANIFIE);
    }

    @Test
    void laBorneDeFinEstIncluseMemeSiLeCronPartQuelquesMillisecondesApres() {
        when(service.configurationManquante()).thenReturn(Optional.empty());

        a("00:00:00.003").lancer();   // 01:00:00.003, comme le cron réel

        verify(service).importer(Declencheur.PLANIFIE);
    }

    @Test
    void horsFenetreRienNePart() {
        a("00:30:00").lancer();   // 01:30
        a("04:00:00").lancer();   // 05:00
        a("08:30:00").lancer();   // 09:30

        verify(service, never()).importer(any());
    }

    @Test
    void journalNonConfigureEstIgnoreEnSilence() {
        when(service.configurationManquante()).thenReturn(Optional.of("JOURNAL_SHEET_ID n'est pas renseigné."));

        a("14:30:00").lancer();

        verify(service, never()).importer(any());
    }

    @Test
    void uneErreurNeCasseJamaisLaTache() {
        when(service.configurationManquante()).thenReturn(Optional.empty());
        when(service.importer(any())).thenThrow(new ServiceExterneException("Google a répondu 503."));

        assertThatCode(() -> a("14:30:00").lancer()).doesNotThrowAnyException();
    }
}
