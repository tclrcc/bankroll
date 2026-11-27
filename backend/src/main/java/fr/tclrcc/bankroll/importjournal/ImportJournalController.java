package fr.tclrcc.bankroll.importjournal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.tclrcc.bankroll.importjournal.domaine.Declencheur;

@RestController
@RequestMapping("/api/import")
class ImportJournalController {

    private final ImportJournalService service;

    ImportJournalController(ImportJournalService service) {
        this.service = service;
    }

    /** Bouton « Synchroniser » : lance un import et renvoie son rapport. */
    @PostMapping("/journal")
    RapportImportDto importer() {
        return service.importer(Declencheur.MANUEL);
    }

    /** Rapport du dernier import (réussi ou en échec) ; 204 si aucun import n'a encore eu lieu. */
    @GetMapping("/dernier")
    ResponseEntity<RapportImportDto> dernier() {
        return service.dernier().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }
}
