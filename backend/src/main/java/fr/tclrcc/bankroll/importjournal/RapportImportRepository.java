package fr.tclrcc.bankroll.importjournal;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RapportImportRepository extends JpaRepository<RapportImport, Long> {

    Optional<RapportImport> findFirstByOrderByIdDesc();

    @Query("select r.id from RapportImport r order by r.id desc")
    List<Long> idsDuPlusRecentAuPlusAncien();
}
