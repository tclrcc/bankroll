package fr.tclrcc.bankroll.ticket;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import fr.tclrcc.bankroll.commun.api.PageDto;
import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/tickets")
class TicketController {

    private final TicketService service;

    TicketController(TicketService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<TicketEnregistreDto> creer(@Valid @RequestBody TicketRequetes.Creation requete) {
        TicketEnregistreDto cree = service.creer(requete);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(cree.ticket().id()).toUri()).body(cree);
    }

    @GetMapping("/{id}")
    TicketDto lire(@PathVariable Long id) {
        return service.lire(id);
    }

    /** Historique : les plus récents d'abord. {@code du}/{@code au} portent sur la journée de jeu. */
    @GetMapping
    PageDto<TicketDto> lister(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) Long categorieId,
            @RequestParam(required = false) StatutTicket statut,
            @RequestParam(required = false) String sport,
            @RequestParam(required = false) Origine origine,
            @RequestParam(required = false) Boolean freebet,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return service.lister(new FiltreTickets(du, au, categorieId, statut, sport, origine, freebet), page, taille);
    }

    @PutMapping("/{id}")
    TicketEnregistreDto modifier(@PathVariable Long id, @Valid @RequestBody TicketRequetes.Modification requete) {
        return service.modifier(id, requete);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void supprimer(@PathVariable Long id) {
        service.supprimer(id);
    }

    @PutMapping("/{id}/selections/{selectionId}/resultat")
    TicketDto regler(@PathVariable Long id, @PathVariable Long selectionId,
            @Valid @RequestBody TicketRequetes.Resultat requete) {
        return service.regler(id, selectionId, requete.resultat());
    }

    @PostMapping("/{id}/cash-out")
    TicketDto cashOut(@PathVariable Long id, @Valid @RequestBody TicketRequetes.CashOut requete) {
        return service.poserCashOut(id, requete.montant());
    }

    @PostMapping("/{id}/annulation")
    TicketDto annuler(@PathVariable Long id) {
        return service.annuler(id);
    }

    @PostMapping("/{id}/statut-derive")
    TicketDto revenirAuStatutDerive(@PathVariable Long id) {
        return service.revenirAuStatutDerive(id);
    }

    @PutMapping("/{id}/gain-credite")
    TicketDto gainCredite(@PathVariable Long id, @Valid @RequestBody TicketRequetes.GainCredite requete) {
        return service.saisirGainCredite(id, requete.gainCredite());
    }
}
