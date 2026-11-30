package fr.tclrcc.bankroll.ticket;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.Ressenti;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/**
 * @param coteEstimee cote recalculée si des sélections sont annulées (SPEC §5.3) : à afficher comme « estimée »,
 *                    jamais appliquée d'office
 */
public record TicketDto(
        Long id,
        Instant datePose,
        LocalDate journeeJeu,
        CategorieDto categorie,
        BigDecimal mise,
        boolean freebet,
        BigDecimal coteFinale,
        boolean boost,
        StatutTicket statut,
        BigDecimal montantCashOut,
        BigDecimal gainCredite,
        BigDecimal gainNet,
        boolean depassementLimite,
        String motifDepassement,
        String note,
        Ressenti ressenti,
        Origine origine,
        int nbSelections,
        BigDecimal coteEstimee,
        List<SelectionDto> selections) {

    public record SelectionDto(
            Long id,
            int ordre,
            String sport,
            String competition,
            String match,
            Instant dateMatch,
            String marche,
            String choix,
            BigDecimal cote,
            BigDecimal coteProposee,
            boolean remplacant,
            String famille,
            ResultatSelection resultat,
            boolean resultatImporte,
            Long propositionId,
            String statutProposition,
            String niveauPari,
            String versionSkill,
            boolean fataleSeule) {
    }

    static TicketDto de(Ticket t) {
        Long fatale = t.selectionFataleSeule().map(Selection::getId).orElse(null);
        List<SelectionDto> selections = t.getSelections().stream()
                .map(s -> new SelectionDto(s.getId(), s.getOrdre(), s.getSport(), s.getCompetition(), s.getMatch(),
                        s.getDateMatch(), s.getMarche(), s.getChoix(), s.getCote(), s.getCoteProposee(),
                        s.isRemplacant(), s.getFamille(), s.getResultat(), s.isResultatImporte(),
                        s.getProposition() == null ? null : s.getProposition().getId(),
                        s.getStatutProposition(), s.getNiveauPari(), s.getVersionSkill(),
                        s.getId() != null && s.getId().equals(fatale)))
                .toList();
        return new TicketDto(t.getId(), t.getDatePose(), t.getJourneeJeu(), CategorieDto.de(t.getCategorie()),
                t.getMise(), t.isFreebet(), t.getCoteFinale(), t.isBoost(), t.getStatut(), t.getMontantCashOut(),
                t.getGainCredite(), t.getGainNet(), t.isDepassementLimite(), t.getMotifDepassement(), t.getNote(),
                t.getRessenti(), t.getOrigine(), t.getNbSelections(), t.coteEstimee().orElse(null), selections);
    }
}
