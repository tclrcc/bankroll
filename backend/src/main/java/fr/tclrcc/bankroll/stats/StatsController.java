package fr.tclrcc.bankroll.stats;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fr.tclrcc.bankroll.stats.domaine.Statistiques;

@RestController
@RequestMapping("/api/stats")
class StatsController {

    private final StatsService service;

    StatsController(StatsService service) {
        this.service = service;
    }

    /** Statistiques d'une période de journées de jeu ({@code du} et {@code au} inclus, facultatifs). */
    @GetMapping
    Statistiques stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return service.calculer(du, au);
    }
}
