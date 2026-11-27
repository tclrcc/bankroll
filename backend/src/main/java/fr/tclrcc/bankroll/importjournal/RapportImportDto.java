package fr.tclrcc.bankroll.importjournal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import fr.tclrcc.bankroll.importjournal.domaine.Declencheur;

/**
 * Rapport d'import (SPEC §7). {@code lues = creees + misesAJour + inchangees + ignorees} ; en cas d'échec
 * ({@code succes = false}), {@code erreur} dit pourquoi et les compteurs sont à 0.
 */
public record RapportImportDto(Long id, Instant date, Declencheur declencheur, boolean succes, String erreur,
        int lues, int creees, int misesAJour, int inchangees, int ignorees, int devenuesAbsentes,
        int resultatsReportes, List<RaisonIgnoree> raisons) {

    /** Lignes ignorées pour une même raison. */
    public record RaisonIgnoree(String raison, int nombre, List<Integer> lignes) {
    }

    static RapportImportDto de(RapportImport r) {
        Map<String, List<Integer>> parRaison = new LinkedHashMap<>();
        for (LigneIgnoree ligne : r.getLignesIgnorees()) {
            parRaison.computeIfAbsent(ligne.raison(), cle -> new ArrayList<>()).add(ligne.ligne());
        }
        List<RaisonIgnoree> raisons = parRaison.entrySet().stream()
                .map(e -> new RaisonIgnoree(e.getKey(), e.getValue().size(), e.getValue()))
                .toList();
        return new RapportImportDto(r.getId(), r.getDateImport(), r.getDeclencheur(), r.isSucces(), r.getErreur(),
                r.getLues(), r.getCreees(), r.getMisesAJour(), r.getInchangees(), r.getIgnorees(),
                r.getDevenuesAbsentes(), r.getResultatsReportes(), raisons);
    }
}
