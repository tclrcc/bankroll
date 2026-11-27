package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Ticket en cours de saisie, soumis au cadre de mise. */
public record NouvelleMise(LocalDate journeeJeu, BigDecimal mise, boolean freebet) {

    public NouvelleMise {
        Objects.requireNonNull(journeeJeu, "journeeJeu");
        Objects.requireNonNull(mise, "mise");
        if (mise.signum() <= 0) {
            throw new IllegalArgumentException("La mise doit être > 0 : " + mise);
        }
    }
}
