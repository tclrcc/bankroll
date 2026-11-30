package fr.tclrcc.bankroll.capture;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import fr.tclrcc.bankroll.capture.domaine.PropositionCandidate;
import fr.tclrcc.bankroll.capture.domaine.RapprochementJournal;
import fr.tclrcc.bankroll.capture.domaine.TicketLu;
import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.PropositionRepository;

/**
 * Lecture d'une capture puis rapprochement avec le journal (SPEC §13). L'image n'est ni enregistrée ni journalisée,
 * le texte lu non plus. Pas de transaction : la lecture dure une à deux secondes et ne doit pas tenir une connexion.
 */
@Service
class CaptureService {

    private static final Logger log = LoggerFactory.getLogger(CaptureService.class);

    private final LecteurCapture lecteur;
    private final PropositionRepository propositions;
    private final Clock horloge;

    CaptureService(LecteurCapture lecteur, PropositionRepository propositions, Clock horloge) {
        this.lecteur = lecteur;
        this.propositions = propositions;
        this.horloge = horloge;
    }

    LectureCaptureDto lire(byte[] image) {
        long debut = System.nanoTime();
        TicketLu ticket;
        try {
            ticket = lecteur.lire(DecodageImage.decoder(image)).orElseThrow(() -> DecodageImage.illisible(
                    "Aucun ticket Betclic lisible sur cette image. Saisissez le ticket à la main.", null));
        } catch (LectureIndisponibleException e) {
            log.warn("Lecture de capture impossible : {}", e.getMessage(), e.getCause());
            throw e;
        }
        log.info("Capture lue : {} ko, {} sélection(s), {} ms", image.length / 1024, ticket.selections().size(),
                Duration.ofNanos(System.nanoTime() - debut).toMillis());
        return rapprocher(ticket);
    }

    private LectureCaptureDto rapprocher(TicketLu ticket) {
        LocalDate journee = JourneeDeJeu.de(horloge.instant());
        Map<Long, Proposition> parId = new LinkedHashMap<>();
        propositions.findByDateBetweenAndVueAuDernierImportTrueOrderByDateAscLigneSourceAscIdAsc(
                journee.minusDays(1), journee.plusDays(1)).forEach(p -> parId.put(p.getId(), p));
        List<RapprochementJournal.Resultat> resultats = RapprochementJournal.rapprocher(ticket.selections(),
                parId.values().stream().map(CaptureService::candidate).toList(), journee);

        List<LectureCaptureDto.SelectionDto> selections = new ArrayList<>();
        for (int i = 0; i < resultats.size(); i++) {
            PropositionCandidate liee = resultats.get(i).proposition();
            PropositionCandidate duMatch = resultats.get(i).duMatch();
            selections.add(LectureCaptureDto.SelectionDto.de(ticket.selections().get(i),
                    liee == null ? null : liee.id(), duMatch == null ? null : parId.get(duMatch.id())));
        }
        return LectureCaptureDto.de(ticket, selections);
    }

    private static PropositionCandidate candidate(Proposition p) {
        return new PropositionCandidate(p.getId(), p.getDate(), p.getMatch(), p.getMarche(), p.getChoix(),
                p.getStatutProposition(), p.getLigneSource() == null ? 0 : p.getLigneSource());
    }
}
