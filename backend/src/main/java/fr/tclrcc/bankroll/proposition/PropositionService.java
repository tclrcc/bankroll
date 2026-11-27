package fr.tclrcc.bankroll.proposition;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PropositionService {

    private final PropositionRepository repository;

    PropositionService(PropositionRepository repository) {
        this.repository = repository;
    }

    /**
     * Propositions de la journée de jeu ± 1 jour, groupées par match. Le journal ne donne que la date du pari (pas
     * d'heure) : les groupes suivent l'ordre date puis ordre du journal.
     */
    @Transactional(readOnly = true)
    List<PropositionsParMatchDto> duJour(LocalDate journee, String sport) {
        Map<List<Object>, List<Proposition>> groupes = new LinkedHashMap<>();
        for (Proposition p : repository.findByDateBetweenAndVueAuDernierImportTrueOrderByDateAscLigneSourceAscIdAsc(
                journee.minusDays(1), journee.plusDays(1))) {
            if (sport != null && !sport.isBlank() && !sport.strip().equalsIgnoreCase(p.getSport())) {
                continue;
            }
            groupes.computeIfAbsent(Arrays.asList(p.getDate(), p.getSport(), p.getCompetition(), p.getMatch()),
                    cle -> new ArrayList<>()).add(p);
        }
        return groupes.values().stream().map(liste -> {
            Proposition premiere = liste.getFirst();
            return new PropositionsParMatchDto(premiere.getDate(), premiere.getSport(), premiere.getCompetition(),
                    premiere.getMatch(), liste.stream().map(PropositionsParMatchDto.PropositionDto::de).toList());
        }).toList();
    }
}
