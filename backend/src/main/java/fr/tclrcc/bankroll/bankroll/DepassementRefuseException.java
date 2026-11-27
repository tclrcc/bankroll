package fr.tclrcc.bankroll.bankroll;

import java.util.List;
import java.util.Map;

import fr.tclrcc.bankroll.bankroll.domaine.Depassement;
import fr.tclrcc.bankroll.commun.api.ConflitMetierException;

/**
 * 409 : une limite bloquante est franchie sans « Je dépasse volontairement ma limite » + motif (SPEC §6).
 * La réponse porte la liste {@code depassements}.
 */
public class DepassementRefuseException extends ConflitMetierException {

    public static final String TYPE = "depassement-limite";

    public DepassementRefuseException(List<Depassement> bloquants) {
        super(TYPE, "Limite dépassée",
                "Une limite est dépassée : renvoie la requête avec depassementAccepte=true et un motif pour confirmer.",
                Map.of("depassements", bloquants.stream().map(DepassementDto::de).toList()));
    }
}
