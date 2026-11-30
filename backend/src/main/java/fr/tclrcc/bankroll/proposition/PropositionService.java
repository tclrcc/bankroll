package fr.tclrcc.bankroll.proposition;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

@Service
class PropositionService {

    private final PropositionRepository repository;

    PropositionService(PropositionRepository repository) {
        this.repository = repository;
    }

    /**
     * Propositions de la journée de jeu ± 1 jour, groupées par match. Le journal ne donne que la date du pari (pas
     * d'heure) : les groupes suivent l'ordre date puis ordre du journal. Chaque proposition porte le nombre de
     * tickets non annulés qui la contiennent ({@code nbTicketsJoues}), sans compter le ticket {@code sauf} (celui
     * qu'on est en train de modifier).
     */
    @Transactional(readOnly = true)
    List<PropositionsParMatchDto> duJour(LocalDate journee, String sport, Long sauf) {
        Map<List<Object>, List<Proposition>> groupes = new LinkedHashMap<>();
        List<Proposition> retenues = new ArrayList<>();
        for (Proposition p : repository.findByDateBetweenAndVueAuDernierImportTrueOrderByDateAscLigneSourceAscIdAsc(
                journee.minusDays(1), journee.plusDays(1))) {
            if (sport != null && !sport.isBlank() && !sport.strip().equalsIgnoreCase(p.getSport())) {
                continue;
            }
            retenues.add(p);
            groupes.computeIfAbsent(Arrays.asList(p.getDate(), p.getSport(), p.getCompetition(), p.getMatch()),
                    cle -> new ArrayList<>()).add(p);
        }
        Map<Long, Long> joues = new HashMap<>();
        if (!retenues.isEmpty()) {
            repository.compterTickets(retenues.stream().map(Proposition::getId).toList(), StatutTicket.ANNULE, sauf)
                    .forEach(n -> joues.put(n.propositionId(), n.nb()));
        }
        return groupes.values().stream().map(liste -> {
            Proposition premiere = liste.getFirst();
            return new PropositionsParMatchDto(premiere.getDate(), premiere.getSport(), premiere.getCompetition(),
                    premiere.getMatch(), liste.stream()
                            .map(p -> PropositionsParMatchDto.PropositionDto.de(p, joues.getOrDefault(p.getId(), 0L).intValue()))
                            .toList());
        }).toList();
    }
}
