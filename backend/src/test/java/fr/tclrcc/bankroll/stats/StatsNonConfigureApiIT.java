package fr.tclrcc.bankroll.stats;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;
import fr.tclrcc.bankroll.parametres.ParametresService;

class StatsNonConfigureApiIT extends AbstractApiIT {

    @Test
    void refuseTantQueLesParametresNeSontPasConfigures() {
        Rep r = get("/stats").problem(409);

        assertThat(r.texte("$.type")).isEqualTo(ParametresService.TYPE_NON_CONFIGURES);
    }
}
