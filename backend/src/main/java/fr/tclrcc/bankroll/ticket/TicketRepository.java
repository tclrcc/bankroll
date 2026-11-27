package fr.tclrcc.bankroll.ticket;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    List<Ticket> findByJourneeJeu(LocalDate journeeJeu);

    List<Ticket> findByJourneeJeuBetween(LocalDate du, LocalDate au);

    List<Ticket> findByStatut(StatutTicket statut);
}
