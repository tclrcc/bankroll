package fr.tclrcc.bankroll.ticket;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategorieTicketRepository extends JpaRepository<CategorieTicket, Long> {

    List<CategorieTicket> findAllByOrderByOrdreAsc();
}
