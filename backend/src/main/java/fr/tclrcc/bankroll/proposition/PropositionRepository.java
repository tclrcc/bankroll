package fr.tclrcc.bankroll.proposition;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PropositionRepository extends JpaRepository<Proposition, Long> {

    Optional<Proposition> findByCleStable(String cleStable);

    List<Proposition> findByDateBetween(LocalDate du, LocalDate au);

    /** Propositions encore présentes dans le journal, dans l'ordre du journal à date égale. */
    List<Proposition> findByDateBetweenAndVueAuDernierImportTrueOrderByDateAscLigneSourceAscIdAsc(LocalDate du,
            LocalDate au);
}
