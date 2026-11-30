package fr.tclrcc.bankroll.stats.domaine;

import java.util.function.Function;

import fr.tclrcc.bankroll.ticket.domaine.Remplacant;

/**
 * Dimensions des tableaux par sélection. Une valeur absente donne « Non renseigné » ; pour les champs repris du
 * journal (statut de proposition, niveau du pari, version de skill), une sélection perso donne « Perso ». Les
 * familles Buteur et Décisif sont ventilées par remplaçant (« Buteur · avec remplaçant » / « Buteur · sans
 * remplaçant », SPEC §8).
 */
public final class ClesSelection {

    public static final String NON_RENSEIGNE = "Non renseigné";
    public static final String PERSO = "Perso";

    public static final String AVEC_REMPLACANT = " · avec remplaçant";
    public static final String SANS_REMPLACANT = " · sans remplaçant";

    public static final Function<SelectionStat, String> FAMILLE = ClesSelection::famille;
    public static final Function<SelectionStat, String> SPORT = s -> texte(s.sport());
    public static final Function<SelectionStat, String> MARCHE = s -> texte(s.marche());
    public static final Function<SelectionStat, String> STATUT_PROPOSITION = s -> duJournal(s, s.statutProposition());
    public static final Function<SelectionStat, String> NIVEAU_PARI = s -> duJournal(s, s.niveauPari());
    public static final Function<SelectionStat, String> VERSION_SKILL = s -> duJournal(s, s.versionSkill());

    private ClesSelection() {
    }

    private static String famille(SelectionStat s) {
        String famille = texte(s.famille());
        if (!Remplacant.familleConcernee(famille)) {
            return famille;
        }
        return famille + (s.remplacant() ? AVEC_REMPLACANT : SANS_REMPLACANT);
    }

    private static String texte(String valeur) {
        return valeur == null || valeur.isBlank() ? NON_RENSEIGNE : valeur.strip();
    }

    private static String duJournal(SelectionStat s, String valeur) {
        return s.liee() ? texte(valeur) : PERSO;
    }
}
