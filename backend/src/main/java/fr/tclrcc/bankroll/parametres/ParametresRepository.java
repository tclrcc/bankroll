package fr.tclrcc.bankroll.parametres;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ParametresRepository extends JpaRepository<Parametres, Short> {

    /** La ligne unique, absente tant que Tony n'a rien configuré. */
    default Optional<Parametres> charger() {
        return findById(Parametres.ID_UNIQUE);
    }
}
