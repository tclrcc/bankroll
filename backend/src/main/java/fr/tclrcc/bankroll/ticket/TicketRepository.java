package fr.tclrcc.bankroll.ticket;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    List<Ticket> findByJourneeJeu(LocalDate journeeJeu);

    List<Ticket> findByJourneeJeuBetween(LocalDate du, LocalDate au);

    List<Ticket> findByStatut(StatutTicket statut);

    /** Tous les tickets avec catégorie et sélections, en une requête (statistiques). */
    @Query("select distinct t from Ticket t join fetch t.categorie left join fetch t.selections")
    List<Ticket> findAllAvecSelections();

    /** Tickets ayant au moins une sélection liée à l'une de ces propositions (report des résultats, SPEC §7). */
    @Query("select distinct t from Ticket t join t.selections s where s.proposition.id in :propositionIds")
    List<Ticket> findAvecSelectionsLieesA(@Param("propositionIds") Collection<Long> propositionIds);
}
