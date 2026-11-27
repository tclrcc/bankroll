package fr.tclrcc.bankroll.bankroll;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MouvementRepository extends JpaRepository<Mouvement, Long> {

    List<Mouvement> findByDateBetweenOrderByDateAsc(LocalDate du, LocalDate au);
}
