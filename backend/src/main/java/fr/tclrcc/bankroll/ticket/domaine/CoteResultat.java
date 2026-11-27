package fr.tclrcc.bankroll.ticket.domaine;

import java.math.BigDecimal;
import java.util.Objects;

/** Cote et résultat d'une sélection, pour le calcul de la cote estimée (SPEC §5.3). */
public record CoteResultat(BigDecimal cote, ResultatSelection resultat) {

    public CoteResultat {
        Objects.requireNonNull(cote, "cote");
        Objects.requireNonNull(resultat, "resultat");
        if (cote.signum() <= 0) {
            throw new IllegalArgumentException("Cote invalide : " + cote);
        }
    }
}
