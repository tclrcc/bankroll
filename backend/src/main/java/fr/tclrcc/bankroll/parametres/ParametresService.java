package fr.tclrcc.bankroll.parametres;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.commun.api.ConflitMetierException;
import fr.tclrcc.bankroll.commun.domaine.Montants;

@Service
public class ParametresService {

    public static final String TYPE_NON_CONFIGURES = "parametres-non-configures";

    private final ParametresRepository repository;

    ParametresService(ParametresRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ParametresReponse lire() {
        return repository.charger()
                .<ParametresReponse>map(ParametresReponse.Configures::de)
                .orElseGet(ParametresReponse.NonConfigures::new);
    }

    @Transactional(readOnly = true)
    public Optional<Parametres> charger() {
        return repository.charger();
    }

    /** Paramètres enregistrés, ou 409 {@code parametres-non-configures}. */
    @Transactional(readOnly = true)
    public Parametres exiger() {
        return repository.charger().orElseThrow(() -> new ConflitMetierException(TYPE_NON_CONFIGURES,
                "Paramètres non configurés",
                "Configure d'abord le capital initial et l'unité dans les paramètres."));
    }

    /** Le premier appel crée la ligne unique, les suivants la modifient. */
    @Transactional
    public ParametresReponse enregistrer(ParametresRequete requete) {
        Parametres p = repository.charger().orElseGet(() -> new Parametres(Montants.euros(requete.capitalInitial()),
                requete.dateDebut(), requete.modeUnite(), Montants.euros(requete.valeurUnite())));
        p.setCapitalInitial(Montants.euros(requete.capitalInitial()));
        p.setDateDebut(requete.dateDebut());
        p.setModeUnite(requete.modeUnite());
        p.setValeurUnite(Montants.euros(requete.valeurUnite()));
        p.setBudgetDepotMensuel(Montants.eurosOuNull(requete.budgetDepotMensuel()));
        p.setPlafondSoiree(Montants.eurosOuNull(requete.plafondSoiree()));
        p.setStopLossMensuel(Montants.eurosOuNull(requete.stopLossMensuel()));
        p.setStopLossHebdo(Montants.eurosOuNull(requete.stopLossHebdo()));
        return ParametresReponse.Configures.de(repository.save(p));
    }
}
