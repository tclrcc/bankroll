package fr.tclrcc.bankroll.importjournal.domaine;

import java.util.List;

/**
 * Ce qu'un import a fait (SPEC §7). {@code lues = creees + misesAJour + inchangees + ignorees.size()}.
 *
 * @param misesAJour       propositions dont le contenu a changé dans le journal, ou revenues après une absence
 * @param inchangees       propositions identiques à la copie locale
 * @param devenuesAbsentes propositions présentes à l'import précédent et absentes de celui-ci
 *                         ({@code vueAuDernierImport = false})
 * @param resultatsReportes sélections dont le résultat a été repris du journal
 */
public record BilanImport(int lues, int creees, int misesAJour, int inchangees, int devenuesAbsentes,
        int resultatsReportes, List<IgnoreeImport> ignorees) {

    public BilanImport {
        ignorees = List.copyOf(ignorees);
    }
}
