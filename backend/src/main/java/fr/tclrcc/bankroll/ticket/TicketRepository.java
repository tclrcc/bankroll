package fr.tclrcc.bankroll.ticket;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findByJourneeJeu(LocalDate journeeJeu);

    List<Ticket> findByJourneeJeuBetween(LocalDate du, LocalDate au);

    List<Ticket> findByStatut(StatutTicket statut);
}
