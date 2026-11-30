package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Ratios des statistiques : décimaux à 4 chiffres (0,1234 = 12,34 %), null quand le dénominateur est nul. */
final class Ratios {

    static final int DECIMALES = 4;

    private Ratios() {
    }

    static BigDecimal ratio(BigDecimal numerateur, BigDecimal denominateur) {
        if (denominateur.signum() == 0) {
            return null;
        }
        return numerateur.divide(denominateur, DECIMALES, RoundingMode.HALF_UP);
    }

    static BigDecimal ratio(long numerateur, long denominateur) {
        return ratio(BigDecimal.valueOf(numerateur), BigDecimal.valueOf(denominateur));
    }
}
