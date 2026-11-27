package fr.tclrcc.bankroll.proposition.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class CleStableTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 11);

    @Test
    void normalisationTrimMinusculesEspacesAccentsConserves() {
        assertThat(CleStable.normaliser("  Équipe   à DOMICILE \t")).isEqualTo("équipe à domicile");
        assertThat(CleStable.normaliser(null)).isEmpty();
    }

    @Test
    void casseEtEspacesNeChangentPasLaCle() {
        IdentitePari a = new IdentitePari(DATE, "Tennis", "Gojo - Humbert", "Gagne au moins 1 set", "Gojo", "Skill v1");
        IdentitePari b = new IdentitePari(DATE, " tennis", "GOJO  -  Humbert", "gagne au moins 1 set ", "gojo",
                "skill V1");

        assertThat(CleStable.base(b)).isEqualTo(CleStable.base(a));
    }

    @Test
    void lesAccentsDistinguentLesCles() {
        IdentitePari a = new IdentitePari(DATE, "Foot", "Brest - Nîmes", "1N2", "Nîmes", "Skill v1");
        IdentitePari b = new IdentitePari(DATE, "Foot", "Brest - Nimes", "1N2", "Nimes", "Skill v1");

        assertThat(CleStable.base(b)).isNotEqualTo(CleStable.base(a));
    }

    @Test
    void chaqueChampCompte() {
        IdentitePari a = new IdentitePari(DATE, "Foot", "PSG - OM", "1N2", "PSG", "Skill v1");

        assertThat(CleStable.base(new IdentitePari(DATE.plusDays(1), "Foot", "PSG - OM", "1N2", "PSG", "Skill v1")))
                .isNotEqualTo(CleStable.base(a));
        assertThat(CleStable.base(new IdentitePari(DATE, "Foot", "PSG - OM", "1N2", "PSG", "Skill v2")))
                .isNotEqualTo(CleStable.base(a));
    }

    @Test
    void troisDoublonsExacts() {
        IdentitePari pari = new IdentitePari(DATE, "Foot", "PSG - OM", "1N2", "PSG", "Skill v1");
        String base = CleStable.base(pari);

        assertThat(CleStable.attribuer(List.of(pari, pari, pari))).containsExactly(base, base + "-2", base + "-3");
        assertThat(base + "-3").hasSizeLessThanOrEqualTo(80);
    }
}
