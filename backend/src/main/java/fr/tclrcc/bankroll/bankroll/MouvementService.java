package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.bankroll.domaine.CadreDeMise;
import fr.tclrcc.bankroll.bankroll.domaine.Decision;
import fr.tclrcc.bankroll.bankroll.domaine.Depassement;
import fr.tclrcc.bankroll.bankroll.domaine.LimitesMise;
import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import fr.tclrcc.bankroll.commun.api.RequeteInvalideException;
import fr.tclrcc.bankroll.commun.api.RessourceIntrouvableException;
import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.parametres.Parametres;
import fr.tclrcc.bankroll.parametres.ParametresRepository;

@Service
class MouvementService {

    private final MouvementRepository repository;
    private final ParametresRepository parametres;

    MouvementService(MouvementRepository repository, ParametresRepository parametres) {
        this.repository = repository;
        this.parametres = parametres;
    }

    @Transactional(readOnly = true)
    List<MouvementDto> lister(LocalDate du, LocalDate au, TypeMouvement type) {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "date").and(Sort.by(Sort.Direction.DESC, "id")))
                .stream()
                .filter(m -> du == null || !m.getDate().isBefore(du))
                .filter(m -> au == null || !m.getDate().isAfter(au))
                .filter(m -> type == null || m.getType() == type)
                .map(MouvementDto::de)
                .toList();
    }

    @Transactional(readOnly = true)
    MouvementDto lire(Long id) {
        return MouvementDto.de(charger(id));
    }

    @Transactional
    MouvementDto creer(MouvementRequetes.Creation requete) {
        MouvementBankroll domaine = valider(requete.type(), requete.date(), requete.montant());
        Mouvement mouvement = new Mouvement(domaine.date(), domaine.type(), domaine.montant(),
                requete.commentaire());
        appliquerBudget(mouvement, null, requete.depassementAccepte(), requete.motifDepassement());
        return MouvementDto.de(repository.save(mouvement));
    }

    /** Le budget dépôts est revérifié, en excluant le mouvement lui-même des existants. */
    @Transactional
    MouvementDto modifier(Long id, MouvementRequetes.Modification requete) {
        Mouvement mouvement = charger(id);
        MouvementBankroll domaine = valider(requete.type(), requete.date(), requete.montant());
        mouvement.setDate(domaine.date());
        mouvement.setType(domaine.type());
        mouvement.setMontant(domaine.montant());
        mouvement.setCommentaire(requete.commentaire());
        appliquerBudget(mouvement, id, requete.depassementAccepte(), requete.motifDepassement());
        return MouvementDto.de(repository.saveAndFlush(mouvement));
    }

    /**
     * Budget dépôts (SPEC §6) : 409 sans « Je dépasse volontairement ma limite » + motif. Le drapeau reflète l'état
     * courant : effacé si le mouvement ne dépasse plus (ou n'est plus un dépôt).
     */
    private void appliquerBudget(Mouvement mouvement, Long idExclu, boolean accepte, String motif) {
        mouvement.effacerDepassement();
        if (mouvement.getType() != TypeMouvement.DEPOT) {
            return;
        }
        LimitesMise limites = parametres.charger().map(Parametres::limites).orElse(LimitesMise.AUCUNE);
        List<MouvementBankroll> existants = repository.findAll().stream()
                .filter(m -> !m.getId().equals(idExclu))
                .map(Mouvement::versDomaine)
                .toList();
        List<Depassement> depassements = CadreDeMise.verifierDepot(limites, mouvement.getDate(),
                mouvement.getMontant(), existants);
        switch (CadreDeMise.decider(depassements, accepte, motif)) {
            case Decision.Refusee refusee -> throw new DepassementRefuseException(refusee.bloquants());
            case Decision.Autorisee autorisee -> {
                if (autorisee.depassementLimite()) {
                    mouvement.accepterDepassement(autorisee.motif());
                }
            }
        }
    }

    @Transactional
    void supprimer(Long id) {
        repository.delete(charger(id));
    }

    private Mouvement charger(Long id) {
        return repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Mouvement", id));
    }

    /** Le domaine porte la règle : montant {@code > 0}, ou signé non nul pour un AJUSTEMENT. */
    private static MouvementBankroll valider(TypeMouvement type, LocalDate date, BigDecimal montant) {
        try {
            return new MouvementBankroll(date, type, Montants.euros(montant));
        } catch (IllegalArgumentException e) {
            throw new RequeteInvalideException(type == TypeMouvement.AJUSTEMENT
                    ? "Le montant d'un ajustement doit être non nul."
                    : "Le montant doit être strictement positif.");
        }
    }
}
