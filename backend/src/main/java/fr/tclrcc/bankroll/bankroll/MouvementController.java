package fr.tclrcc.bankroll.bankroll;

import java.time.LocalDate;
import java.util.List;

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

import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/mouvements")
class MouvementController {

    private final MouvementService service;

    MouvementController(MouvementService service) {
        this.service = service;
    }

    @GetMapping
    List<MouvementDto> lister(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) TypeMouvement type) {
        return service.lister(du, au, type);
    }

    @GetMapping("/{id}")
    MouvementDto lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PostMapping
    ResponseEntity<MouvementDto> creer(@Valid @RequestBody MouvementRequetes.Creation requete) {
        MouvementDto cree = service.creer(requete);
        return ResponseEntity.created(
                ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(cree.id()).toUri())
                .body(cree);
    }

    @PutMapping("/{id}")
    MouvementDto modifier(@PathVariable Long id, @Valid @RequestBody MouvementRequetes.Modification requete) {
        return service.modifier(id, requete);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void supprimer(@PathVariable Long id) {
        service.supprimer(id);
    }
}
