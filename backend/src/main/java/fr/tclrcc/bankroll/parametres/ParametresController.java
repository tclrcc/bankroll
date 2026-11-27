package fr.tclrcc.bankroll.parametres;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/parametres")
class ParametresController {

    private final ParametresService service;

    ParametresController(ParametresService service) {
        this.service = service;
    }

    @GetMapping
    ParametresReponse lire() {
        return service.lire();
    }

    @PutMapping
    ParametresReponse modifier(@Valid @RequestBody ParametresRequete requete) {
        return service.enregistrer(requete);
    }
}
