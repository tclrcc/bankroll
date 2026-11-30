package fr.tclrcc.bankroll.capture;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import fr.tclrcc.bankroll.capture.domaine.Avertissement;
import fr.tclrcc.bankroll.capture.domaine.Champ;
import fr.tclrcc.bankroll.capture.domaine.ControlesCapture;
import fr.tclrcc.bankroll.capture.domaine.SelectionLue;
import fr.tclrcc.bankroll.capture.domaine.TicketLu;
import fr.tclrcc.bankroll.capture.domaine.TypeTicketLu;
import fr.tclrcc.bankroll.proposition.Proposition;

/**
 * Ticket pré-rempli, à vérifier par Tony avant l'enregistrement (rien n'est enregistré ici). Un champ illisible vaut
 * null et figure dans {@code aVerifier}.
 */
public record LectureCaptureDto(TypeTicketLu type, Integer nbAnnonce, BigDecimal coteTotale, BigDecimal mise,
        BigDecimal gainsPossibles, List<Champ> aVerifier, List<Avertissement> avertissements,
        List<SelectionDto> selections) {

    /**
     * Champs tels que lus sur la capture.
     *
     * @param propositionId proposition du journal reconnue, null : sélection perso
     * @param matchJournal  match reconnu au journal, même sans proposition liée
     */
    public record SelectionDto(String match, String marche, String choix, BigDecimal cote, boolean remplacant,
            String famille, List<Champ> aVerifier, Long propositionId, MatchJournalDto matchJournal) {

        static SelectionDto de(SelectionLue s, Long propositionId, Proposition duMatch) {
            return new SelectionDto(s.match(), s.marche(), s.choix(), s.cote(), s.remplacant(), s.famille(),
                    trier(s.doutes().keySet()), propositionId, duMatch == null ? null : MatchJournalDto.de(duMatch));
        }
    }

    /** Identité d'un groupe de {@code GET /api/propositions}. */
    public record MatchJournalDto(LocalDate date, String sport, String competition, String match) {

        static MatchJournalDto de(Proposition p) {
            return new MatchJournalDto(p.getDate(), p.getSport(), p.getCompetition(), p.getMatch());
        }
    }

    static LectureCaptureDto de(TicketLu ticket, List<SelectionDto> selections) {
        return new LectureCaptureDto(ticket.type(), ticket.nbAnnonce(), ticket.coteTotale(), ticket.mise(),
                ticket.gainsPossibles(), trier(ticket.doutes().keySet()), ControlesCapture.controler(ticket),
                selections);
    }

    private static List<Champ> trier(Collection<Champ> champs) {
        return champs.stream().sorted().toList();
    }
}
