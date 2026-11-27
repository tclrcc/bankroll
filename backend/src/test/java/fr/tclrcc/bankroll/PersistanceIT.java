package fr.tclrcc.bankroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import fr.tclrcc.bankroll.bankroll.Mouvement;
import fr.tclrcc.bankroll.bankroll.MouvementRepository;
import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import fr.tclrcc.bankroll.parametres.ParametresRepository;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.PropositionRepository;
import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import fr.tclrcc.bankroll.ticket.CategorieTicket;
import fr.tclrcc.bankroll.ticket.CategorieTicketRepository;
import fr.tclrcc.bankroll.ticket.Selection;
import fr.tclrcc.bankroll.ticket.Ticket;
import fr.tclrcc.bankroll.ticket.TicketRepository;
import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

/** Schéma Liquibase + entités JPA sur un vrai PostgreSQL 17 (la validation Hibernate tourne au démarrage). */
class PersistanceIT extends AbstractIntegrationTest {

    private static final Instant POSE = Instant.parse("2026-11-27T19:30:00Z");

    @Autowired
    private TicketRepository tickets;
    @Autowired
    private CategorieTicketRepository categories;
    @Autowired
    private PropositionRepository propositions;
    @Autowired
    private MouvementRepository mouvements;
    @Autowired
    private ParametresRepository parametres;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transaction;

    @AfterEach
    void nettoyer() {
        tickets.deleteAll();
        propositions.deleteAll();
        mouvements.deleteAll();
    }

    @Test
    void categoriesInitialesDansLOrdre() {
        assertThat(categories.findAllByOrderByOrdreAsc())
                .extracting(CategorieTicket::getLibelle)
                .containsExactly("Confiance", "Phare", "Fun", "Giga fun", "Pour vibrer", "Ticket global",
                        "Joueurs / buteurs", "Scores exacts", "Simple belle cote", "Autre");
        assertThat(categories.findAll()).allMatch(CategorieTicket::isActive);
    }

    @Test
    void parametresNonConfiguresAuDepart() {
        assertThat(parametres.charger()).isEmpty();
    }

    @Test
    void ticketEtSelectionsEnregistresPuisRelus() {
        Proposition proposition = propositions.save(proposition("cle-1"));
        Long id = transaction.execute(statut -> {
            Ticket ticket = new Ticket(POSE, confiance(), new BigDecimal("5"), false, new BigDecimal("3.62"));
            ticket.ajouterSelection(Selection.depuisProposition(proposition, new BigDecimal("1.81")));
            ticket.ajouterSelection(new Selection("Tennis", "ATP Finals", "Sinner - Alcaraz", "Vainqueur", "Sinner",
                    new BigDecimal("2")));
            return tickets.save(ticket).getId();
        });

        transaction.executeWithoutResult(statut -> {
            Ticket relu = tickets.findById(id).orElseThrow();
            assertThat(relu.getJourneeJeu()).isEqualTo(LocalDate.of(2026, 11, 27));
            assertThat(relu.getStatut()).isEqualTo(StatutTicket.EN_COURS);
            assertThat(relu.getGainNet()).isNull();
            assertThat(relu.getOrigine()).isEqualTo(Origine.MIXTE);
            assertThat(relu.getNbSelections()).isEqualTo(2);
            assertThat(relu.getCoteFinale()).isEqualTo(new BigDecimal("3.620"));
            assertThat(relu.getSelections()).extracting(Selection::getMatch)
                    .containsExactly("PSG - OM", "Sinner - Alcaraz");
            assertThat(relu.getSelections().getFirst().getProposition().getId()).isEqualTo(proposition.getId());
            assertThat(relu.getSelections().getFirst().getVersionSkill()).isEqualTo("Skill v3");
        });
        assertThat(tickets.findByJourneeJeu(LocalDate.of(2026, 11, 27))).hasSize(1);
    }

    @Test
    void coteFinaleGigaFunDe250000() {
        Long id = transaction.execute(statut -> {
            Ticket ticket = new Ticket(POSE, confiance(), new BigDecimal("1"), false, new BigDecimal("250000.000"));
            ticket.ajouterSelection(new Selection("Foot", "Ligue 1", "PSG - OM", "Score exact", "7-6",
                    new BigDecimal("500")));
            return tickets.save(ticket).getId();
        });

        assertThat(jdbc.queryForObject("SELECT cote_finale FROM ticket WHERE id = ?", BigDecimal.class, id))
                .isEqualTo(new BigDecimal("250000.000"));
    }

    @Test
    void cleStableUnique() {
        propositions.saveAndFlush(proposition("cle-doublon"));

        assertThatThrownBy(() -> propositions.saveAndFlush(proposition("cle-doublon")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void contraintesDeLaBase() {
        Long categorie = confiance().getId();
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO ticket (date_pose, journee_jeu, categorie_id, mise, cote_finale, statut, origine, nb_selections)
                VALUES (now(), current_date, ?, 0, 2.0, 'EN_COURS', 'PERSO', 1)""", categorie))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO ticket (date_pose, journee_jeu, categorie_id, mise, cote_finale, statut, origine, nb_selections)
                VALUES (now(), current_date, ?, 10, 2.0, 'CASH_OUT', 'PERSO', 1)""", categorie))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> mouvements.saveAndFlush(
                new Mouvement(LocalDate.of(2026, 11, 2), TypeMouvement.DEPOT, new BigDecimal("-5"), null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ajustementNegatifAccepte() {
        Mouvement ajustement = mouvements.saveAndFlush(
                new Mouvement(LocalDate.of(2026, 11, 2), TypeMouvement.AJUSTEMENT, new BigDecimal("-3.20"), "recalage"));

        assertThat(mouvements.findById(ajustement.getId()).orElseThrow().getMontant())
                .isEqualByComparingTo("-3.20");
    }

    private CategorieTicket confiance() {
        return categories.findAllByOrderByOrdreAsc().getFirst();
    }

    private static Proposition proposition(String cle) {
        return new Proposition(cle, new PropositionLue(LocalDate.of(2026, 11, 27), "Foot", "Ligue 1", "PSG - OM",
                "Plus de 2,5 buts", "Oui", new BigDecimal("1.810"), ResultatProposition.EN_ATTENTE, null, null, "L1",
                "Principal", "✅", "Skill v3", "Buts du match", 12), Instant.now());
    }
}
