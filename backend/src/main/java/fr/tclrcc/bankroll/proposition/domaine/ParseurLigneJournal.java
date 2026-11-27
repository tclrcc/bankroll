package fr.tclrcc.bankroll.proposition.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import fr.tclrcc.bankroll.commun.domaine.Montants;

/**
 * Lecture d'une ligne de l'onglet Journal (plage A:AE), selon le mapping de SPEC §4.5. Les colonnes non listées sont
 * ignorées. Une ligne sans date (ou date illisible) ou sans match est ignorée avec sa raison.
 */
public final class ParseurLigneJournal {

    static final int A_DATE = 0;
    static final int B_SPORT = 1;
    static final int C_COMPETITION = 2;
    static final int D_MATCH = 3;
    static final int E_MARCHE = 4;
    static final int F_SELECTION = 5;
    static final int G_COTE = 6;
    static final int N_RESULTAT = 13;
    static final int Q_COMMENTAIRE = 16;
    static final int S_SURFACE = 18;
    static final int T_NIVEAU = 19;
    static final int AA_STATUT = 26;
    static final int AB_NIVEAU_PARI = 27;
    static final int AC_VERSION_SKILL = 28;
    static final int AD_FAMILLE = 29;

    private ParseurLigneJournal() {
    }

    /**
     * @param cellules    valeurs de la ligne (l'API Sheets omet les cellules vides en fin de ligne)
     * @param ligneSource numéro de ligne dans le Sheets, informatif
     */
    public static LigneJournal parser(List<?> cellules, int ligneSource) {
        String dateBrute = texte(cellules, A_DATE);
        if (dateBrute == null && !(cellule(cellules, A_DATE) instanceof Number)) {
            return new LigneJournal.Ignoree(ligneSource, "date absente");
        }
        Optional<LocalDate> date = ValeursCellule.date(cellule(cellules, A_DATE));
        if (date.isEmpty()) {
            return new LigneJournal.Ignoree(ligneSource, "date illisible : " + dateBrute);
        }
        String match = texte(cellules, D_MATCH);
        if (match == null) {
            return new LigneJournal.Ignoree(ligneSource, "match absent");
        }
        BigDecimal cote = ValeursCellule.nombre(cellule(cellules, G_COTE)).map(Montants::cote).orElse(null);
        return new LigneJournal.Valide(new PropositionLue(
                date.get(),
                texte(cellules, B_SPORT),
                texte(cellules, C_COMPETITION),
                match,
                texte(cellules, E_MARCHE),
                texte(cellules, F_SELECTION),
                cote,
                ResultatProposition.depuisCode(texte(cellules, N_RESULTAT)),
                texte(cellules, Q_COMMENTAIRE),
                texte(cellules, S_SURFACE),
                texte(cellules, T_NIVEAU),
                texte(cellules, AA_STATUT),
                texte(cellules, AB_NIVEAU_PARI),
                texte(cellules, AC_VERSION_SKILL),
                texte(cellules, AD_FAMILLE),
                ligneSource));
    }

    private static Object cellule(List<?> cellules, int index) {
        return cellules != null && index < cellules.size() ? cellules.get(index) : null;
    }

    private static String texte(List<?> cellules, int index) {
        return ValeursCellule.texte(cellule(cellules, index));
    }
}
