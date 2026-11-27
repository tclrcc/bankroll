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
        String commentaire = requete.commentaire();
        if (requete.type() == TypeMouvement.DEPOT) {
            LimitesMise limites = parametres.charger().map(p -> p.limites()).orElse(LimitesMise.AUCUNE);
            List<MouvementBankroll> existants = repository.findAll().stream().map(Mouvement::versDomaine).toList();
            List<Depassement> depassements = CadreDeMise.verifierDepot(limites, domaine.date(), domaine.montant(),
                    existants);
            switch (CadreDeMise.decider(depassements, requete.depassementAccepte(), requete.motifDepassement())) {
                case Decision.Refusee refusee -> throw new DepassementRefuseException(refusee.bloquants());
                case Decision.Autorisee autorisee -> {
                    if (autorisee.depassementLimite()) {
                        // Le mouvement n'a pas de champ dédié : le motif est conservé dans le commentaire.
                        String motif = "Dépassement du budget dépôts : " + autorisee.motif();
                        commentaire = commentaire == null || commentaire.isBlank() ? motif : commentaire + " — " + motif;
                    }
                }
            }
        }
        return MouvementDto.de(repository.save(new Mouvement(domaine.date(), domaine.type(), domaine.montant(),
                commentaire)));
    }

    @Transactional
    MouvementDto modifier(Long id, MouvementRequetes.Modification requete) {
        Mouvement mouvement = charger(id);
        MouvementBankroll domaine = valider(requete.type(), requete.date(), requete.montant());
        mouvement.setDate(domaine.date());
        mouvement.setType(domaine.type());
        mouvement.setMontant(domaine.montant());
        mouvement.setCommentaire(requete.commentaire());
        return MouvementDto.de(repository.saveAndFlush(mouvement));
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
