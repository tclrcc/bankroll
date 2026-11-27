package fr.tclrcc.bankroll.importjournal.domaine;

import java.util.ArrayList;
import java.util.List;

import fr.tclrcc.bankroll.proposition.domaine.CleStable;
import fr.tclrcc.bankroll.proposition.domaine.LigneJournal;
import fr.tclrcc.bankroll.proposition.domaine.ParseurLigneJournal;
import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;

/**
 * Lecture de toute la plage {@code A2:AE} du journal : lignes valides avec leur clé stable, lignes ignorées avec leur
 * raison. {@code lues = propositions + ignorees}.
 *
 * @param lues nombre de lignes reçues de l'API Sheets (en-têtes exclus)
 */
public record AnalyseJournal(int lues, List<PropositionAvecCle> propositions, List<IgnoreeImport> ignorees) {

    /** La plage est lue à partir de la ligne 2 (la ligne 1 porte les en-têtes). */
    static final int PREMIERE_LIGNE = 2;

    public AnalyseJournal {
        propositions = List.copyOf(propositions);
        ignorees = List.copyOf(ignorees);
    }

    /**
     * @param lignes cellules de chaque ligne, dans l'ordre du Sheets (l'API omet les cellules vides en fin de ligne et
     *               renvoie {@code []} pour une ligne entièrement vide)
     */
    public static AnalyseJournal analyser(List<? extends List<?>> lignes) {
        List<PropositionLue> valides = new ArrayList<>();
        List<IgnoreeImport> ignorees = new ArrayList<>();
        for (int i = 0; i < lignes.size(); i++) {
            int numero = PREMIERE_LIGNE + i;
            List<?> cellules = lignes.get(i);
            if (estVide(cellules)) {
                ignorees.add(new IgnoreeImport(numero, "ligne vide"));
                continue;
            }
            switch (ParseurLigneJournal.parser(cellules, numero)) {
                case LigneJournal.Valide valide -> valides.add(valide.proposition());
                case LigneJournal.Ignoree ignoree -> ignorees.add(new IgnoreeImport(numero, ignoree.raison()));
            }
        }
        List<String> cles = CleStable.attribuer(valides.stream().map(PropositionLue::identite).toList());
        List<PropositionAvecCle> propositions = new ArrayList<>(valides.size());
        for (int i = 0; i < valides.size(); i++) {
            propositions.add(new PropositionAvecCle(cles.get(i), valides.get(i)));
        }
        return new AnalyseJournal(lignes.size(), propositions, ignorees);
    }

    private static boolean estVide(List<?> cellules) {
        return cellules == null || cellules.stream().allMatch(c -> c == null || c.toString().isBlank());
    }
}
