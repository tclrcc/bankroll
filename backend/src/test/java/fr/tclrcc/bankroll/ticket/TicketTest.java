package fr.tclrcc.bankroll.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/** L'entité branche bien le domaine (sans base de données). */
class TicketTest {

    private static final Instant POSE = Instant.parse("2026-11-27T23:40:00Z"); // 28/11 00:40 à Paris

    @Test
    void recalculDuStatutEtDuGainAuFilDesResultats() {
        Ticket ticket = combine();
        ticket.recalculer();
        assertThat(ticket.getJourneeJeu()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.EN_COURS);
        assertThat(ticket.getGainNet()).isNull();
        assertThat(ticket.getOrigine()).isEqualTo(Origine.MIXTE);
        assertThat(ticket.getNbSelections()).isEqualTo(2);

        ticket.getSelections().forEach(s -> s.modifierResultatManuellement(ResultatSelection.GAGNE));
        ticket.recalculer();
        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.GAGNE);
        assertThat(ticket.getGainNet()).isEqualTo(new BigDecimal("13.10"));
    }

    @Test
    @DisplayName("gainCredite saisi puis sélection passée PERDU → −mise et gainCredite effacé")
    void gainCrediteEffaceQuandLeTicketDevientPerdu() {
        Ticket ticket = combine();
        ticket.getSelections().forEach(s -> s.modifierResultatManuellement(ResultatSelection.GAGNE));
        ticket.recalculer();
        ticket.setGainCredite(new BigDecimal("47.30"));
        ticket.recalculer();
        assertThat(ticket.getGainNet()).isEqualTo(new BigDecimal("42.30"));

        ticket.getSelections().getFirst().modifierResultatManuellement(ResultatSelection.PERDU);
        ticket.recalculer();

        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.PERDU);
        assertThat(ticket.getGainNet()).isEqualTo(new BigDecimal("-5.00"));
        assertThat(ticket.getGainCredite()).isNull();
    }

    @Test
    void retourAuStatutDeriveApresCashOutPoseParErreur() {
        Ticket ticket = combine();
        ticket.getSelections().forEach(s -> s.modifierResultatManuellement(ResultatSelection.GAGNE));
        ticket.poserCashOut(new BigDecimal("6.00"));
        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.CASH_OUT);

        ticket.revenirAuStatutDerive();

        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.GAGNE);
        assertThat(ticket.getMontantCashOut()).isNull();
        assertThat(ticket.getGainNet()).isEqualTo(new BigDecimal("13.10"));
    }

    @Test
    void cashOutManuelResisteAuRecalcul() {
        Ticket ticket = combine();
        ticket.poserCashOut(new BigDecimal("8"));
        ticket.getSelections().getFirst().modifierResultatManuellement(ResultatSelection.PERDU);
        ticket.recalculer();

        assertThat(ticket.getStatut()).isEqualTo(StatutTicket.CASH_OUT);
        assertThat(ticket.getGainNet()).isEqualTo(new BigDecimal("3.00"));
    }

    @Test
    void resultatImporteSuitLeJournalJusquACorrectionManuelle() {
        Ticket ticket = combine();
        Selection liee = ticket.getSelections().getFirst();

        assertThat(liee.appliquerResultatImporte(ResultatProposition.GAGNE)).isTrue();
        assertThat(liee.isResultatImporte()).isTrue();
        assertThat(liee.appliquerResultatImporte(ResultatProposition.PERDU)).isTrue();
        assertThat(liee.getResultat()).isEqualTo(ResultatSelection.PERDU);

        liee.modifierResultatManuellement(ResultatSelection.GAGNE);
        assertThat(liee.appliquerResultatImporte(ResultatProposition.PERDU)).isFalse();
        assertThat(liee.getResultat()).isEqualTo(ResultatSelection.GAGNE);
        assertThat(liee.isResultatImporte()).isFalse();
    }

    @Test
    void snapshotDeLaPropositionALaLiaison() {
        Selection liee = combine().getSelections().getFirst();

        assertThat(liee.getFamille()).isEqualTo("Buts du match");
        assertThat(liee.getStatutProposition()).isEqualTo("Principal");
        assertThat(liee.getNiveauPari()).isEqualTo("✅");
        assertThat(liee.getVersionSkill()).isEqualTo("Skill v3");
        assertThat(liee.getOrdre()).isEqualTo(1);
    }

    static Ticket combine() {
        Ticket ticket = new Ticket(POSE, new CategorieTicket("Confiance", 1), new BigDecimal("5"), false,
                new BigDecimal("3.62"));
        ticket.ajouterSelection(Selection.depuisProposition(proposition(), new BigDecimal("1.81")));
        ticket.ajouterSelection(new Selection("Tennis", "ATP Finals", "Sinner - Alcaraz", "Vainqueur", "Sinner",
                new BigDecimal("2.00")));
        return ticket;
    }

    static Proposition proposition() {
        return new Proposition("cle-test", new PropositionLue(LocalDate.of(2026, 11, 27), "Foot", "Ligue 1",
                "PSG - OM", "Plus de 2,5 buts", "Oui", new BigDecimal("1.810"), ResultatProposition.EN_ATTENTE,
                null, null, "L1", "Principal", "✅", "Skill v3", "Buts du match", 12), Instant.now());
    }
}
