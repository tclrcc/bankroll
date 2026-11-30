package fr.tclrcc.bankroll.proposition;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;

@RestController
@RequestMapping("/api/propositions")
class PropositionController {

    private final PropositionService service;
    private final Clock horloge;

    PropositionController(PropositionService service, Clock horloge) {
        this.service = service;
        this.horloge = horloge;
    }

    /**
     * {@code journee} : journée de jeu AAAA-MM-JJ (par défaut : la journée de jeu en cours). {@code sauf} : ticket en
     * cours de modification, exclu du compte « jouée ×n ».
     */
    @GetMapping
    List<PropositionsParMatchDto> duJour(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journee,
            @RequestParam(required = false) String sport,
            @RequestParam(required = false) Long sauf) {
        return service.duJour(journee != null ? journee : JourneeDeJeu.de(horloge.instant()), sport, sauf);
    }
}
