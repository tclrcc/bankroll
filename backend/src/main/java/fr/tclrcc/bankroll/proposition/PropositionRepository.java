package fr.tclrcc.bankroll.proposition;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;

public interface PropositionRepository extends JpaRepository<Proposition, Long> {

    Optional<Proposition> findByCleStable(String cleStable);

    List<Proposition> findByDateBetween(LocalDate du, LocalDate au);

    /** Propositions encore présentes dans le journal, dans l'ordre du journal à date égale. */
    List<Proposition> findByDateBetweenAndVueAuDernierImportTrueOrderByDateAscLigneSourceAscIdAsc(LocalDate du,
            LocalDate au);

    /** Nombre de tickets non annulés (hors {@code sauf}, si renseigné) qui contiennent chaque proposition. */
    @Query("""
            select new fr.tclrcc.bankroll.proposition.NbTickets(s.proposition.id, count(distinct s.ticket.id))
            from Selection s
            where s.proposition.id in :ids and s.ticket.statut <> :annule
              and (:sauf is null or s.ticket.id <> :sauf)
            group by s.proposition.id
            """)
    List<NbTickets> compterTickets(@Param("ids") Collection<Long> ids, @Param("annule") StatutTicket annule,
            @Param("sauf") Long sauf);
}
