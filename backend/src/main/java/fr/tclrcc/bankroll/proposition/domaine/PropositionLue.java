package fr.tclrcc.bankroll.proposition.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Une ligne valide du journal, colonnes de SPEC §4.5. */
public record PropositionLue(
        LocalDate date,
        String sport,
        String competition,
        String match,
        String marche,
        String choix,
        BigDecimal cote,
        ResultatProposition resultat,
        String commentaire,
        String surface,
        String niveauCompetition,
        String statutProposition,
        String niveauPari,
        String versionSkill,
        String famille,
        int ligneSource) {

    public IdentitePari identite() {
        return new IdentitePari(date, sport, match, marche, choix, versionSkill);
    }
}
