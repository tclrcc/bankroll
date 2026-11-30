package fr.tclrcc.bankroll.stats.domaine;

import java.util.function.Function;

/**
 * Dimensions des tableaux par sélection. Une valeur absente donne « Non renseigné » ; pour les champs repris du
 * journal (statut de proposition, niveau du pari, version de skill), une sélection perso donne « Perso ».
 */
public final class ClesSelection {

    public static final String NON_RENSEIGNE = "Non renseigné";
    public static final String PERSO = "Perso";

    public static final Function<SelectionStat, String> FAMILLE = s -> texte(s.famille());
    public static final Function<SelectionStat, String> SPORT = s -> texte(s.sport());
    public static final Function<SelectionStat, String> MARCHE = s -> texte(s.marche());
    public static final Function<SelectionStat, String> STATUT_PROPOSITION = s -> duJournal(s, s.statutProposition());
    public static final Function<SelectionStat, String> NIVEAU_PARI = s -> duJournal(s, s.niveauPari());
    public static final Function<SelectionStat, String> VERSION_SKILL = s -> duJournal(s, s.versionSkill());

    private ClesSelection() {
    }

    private static String texte(String valeur) {
        return valeur == null || valeur.isBlank() ? NON_RENSEIGNE : valeur.strip();
    }

    private static String duJournal(SelectionStat s, String valeur) {
        return s.liee() ? texte(valeur) : PERSO;
    }
}
