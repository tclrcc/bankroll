package fr.tclrcc.bankroll.proposition;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;

/**
 * Propositions d'un même match (SPEC §8 : « groupées par match »).
 * {@code nbTicketsJoues} : nombre de tickets non annulés qui contiennent la proposition (badge « Jouée ×n »).
 */
public record PropositionsParMatchDto(LocalDate date, String sport, String competition, String match,
        List<PropositionDto> propositions) {

    public record PropositionDto(Long id, String marche, String choix, BigDecimal cote, ResultatProposition resultat,
            String statutProposition, String niveauPari, String versionSkill, String famille, String commentaire,
            String surface, String niveauCompetition, int nbTicketsJoues) {

        static PropositionDto de(Proposition p, int nbTicketsJoues) {
            return new PropositionDto(p.getId(), p.getMarche(), p.getChoix(), p.getCote(), p.getResultat(),
                    p.getStatutProposition(), p.getNiveauPari(), p.getVersionSkill(), p.getFamille(),
                    p.getCommentaire(), p.getSurface(), p.getNiveauCompetition(), nbTicketsJoues);
        }
    }
}
