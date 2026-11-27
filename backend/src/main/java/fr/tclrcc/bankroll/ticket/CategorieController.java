package fr.tclrcc.bankroll.ticket;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/categories")
class CategorieController {

    private final CategorieService service;

    CategorieController(CategorieService service) {
        this.service = service;
    }

    @GetMapping
    List<CategorieDto> lister(@RequestParam(defaultValue = "false") boolean actives) {
        return service.lister(actives);
    }

    @PostMapping
    ResponseEntity<CategorieDto> creer(@Valid @RequestBody CategorieRequetes.Creation requete) {
        CategorieDto cree = service.creer(requete);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(cree.id()).toUri()).body(cree);
    }

    @PutMapping("/ordre")
    List<CategorieDto> reordonner(@Valid @RequestBody CategorieRequetes.Ordre requete) {
        return service.reordonner(requete);
    }

    @PutMapping("/{id}")
    CategorieDto modifier(@PathVariable Long id, @Valid @RequestBody CategorieRequetes.Modification requete) {
        return service.modifier(id, requete);
    }
}
