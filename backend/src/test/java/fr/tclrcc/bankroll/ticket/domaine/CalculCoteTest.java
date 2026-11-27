package fr.tclrcc.bankroll.ticket.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculCoteTest {

    @Test
    void preRemplieProduitArrondiUneSeuleFois() {
        // 1,55 × 1,45 × 2,05 = 4,6074… → 4,61
        assertThat(CalculCote.preRemplie(cotes("1.55", "1.45", "2.05"))).isEqualTo(new BigDecimal("4.61"));
        // 1,125 × 1,1 = 1,2375 → 1,24 (HALF_UP)
        assertThat(CalculCote.preRemplie(cotes("1.125", "1.1"))).isEqualTo(new BigDecimal("1.24"));
    }

    @Test
    void preRemplieDUnSimple() {
        assertThat(CalculCote.preRemplie(cotes("1.85"))).isEqualTo(new BigDecimal("1.85"));
    }

    @Test
    void estimeeVideSansAnnulation() {
        assertThat(CalculCote.estimeeApresAnnulation(new BigDecimal("4.62"), List.of(
                new CoteResultat(new BigDecimal("2.10"), ResultatSelection.GAGNE),
                new CoteResultat(new BigDecimal("2.20"), ResultatSelection.EN_ATTENTE)))).isEmpty();
    }

    @Test
    void estimeeAvecPlusieursAnnulees() {
        // 10,00 / (2,00 × 1,60) = 3,125 → 3,13
        assertThat(CalculCote.estimeeApresAnnulation(new BigDecimal("10.00"), List.of(
                new CoteResultat(new BigDecimal("2.00"), ResultatSelection.ANNULE),
                new CoteResultat(new BigDecimal("1.60"), ResultatSelection.ANNULE),
                new CoteResultat(new BigDecimal("3.125"), ResultatSelection.GAGNE))))
                .contains(new BigDecimal("3.13"));
    }

    private static List<BigDecimal> cotes(String... valeurs) {
        return java.util.Arrays.stream(valeurs).map(BigDecimal::new).toList();
    }
}
