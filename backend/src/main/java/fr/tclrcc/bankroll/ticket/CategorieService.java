package fr.tclrcc.bankroll.ticket;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.commun.api.ConflitMetierException;
import fr.tclrcc.bankroll.commun.api.RequeteInvalideException;
import fr.tclrcc.bankroll.commun.api.RessourceIntrouvableException;

@Service
class CategorieService {

    private final CategorieTicketRepository repository;

    CategorieService(CategorieTicketRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    List<CategorieDto> lister(boolean seulementActives) {
        return repository.findAllByOrderByOrdreAsc().stream()
                .filter(c -> !seulementActives || c.isActive())
                .map(CategorieDto::de)
                .toList();
    }

    @Transactional
    CategorieDto creer(CategorieRequetes.Creation requete) {
        String libelle = requete.libelle().strip();
        verifierLibelleLibre(libelle, null);
        int ordre = repository.findAllByOrderByOrdreAsc().stream().mapToInt(CategorieTicket::getOrdre).max()
                .orElse(0) + 1;
        return CategorieDto.de(repository.save(new CategorieTicket(libelle, ordre)));
    }

    @Transactional
    CategorieDto modifier(Long id, CategorieRequetes.Modification requete) {
        CategorieTicket categorie = repository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Catégorie", id));
        String libelle = requete.libelle().strip();
        verifierLibelleLibre(libelle, id);
        categorie.setLibelle(libelle);
        categorie.setActive(requete.active());
        return CategorieDto.de(repository.saveAndFlush(categorie));
    }

    @Transactional
    List<CategorieDto> reordonner(CategorieRequetes.Ordre requete) {
        List<CategorieTicket> toutes = repository.findAllByOrderByOrdreAsc();
        Set<Long> attendus = new HashSet<>(toutes.stream().map(CategorieTicket::getId).toList());
        if (requete.ids().size() != attendus.size() || !attendus.equals(new HashSet<>(requete.ids()))) {
            throw new RequeteInvalideException("La liste doit contenir une fois chaque catégorie existante.");
        }
        for (int i = 0; i < requete.ids().size(); i++) {
            Long id = requete.ids().get(i);
            toutes.stream().filter(c -> c.getId().equals(id)).findFirst().orElseThrow().setOrdre(i + 1);
        }
        repository.saveAllAndFlush(toutes);
        return lister(false);
    }

    private void verifierLibelleLibre(String libelle, Long idCourant) {
        boolean pris = repository.findAll().stream()
                .anyMatch(c -> c.getLibelle().equalsIgnoreCase(libelle) && !c.getId().equals(idCourant));
        if (pris) {
            throw new ConflitMetierException("categorie-existante", "Catégorie existante",
                    "Une catégorie « " + libelle + " » existe déjà.");
        }
    }
}
