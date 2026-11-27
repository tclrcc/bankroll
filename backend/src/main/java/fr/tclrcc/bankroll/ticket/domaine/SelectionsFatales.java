package fr.tclrcc.bankroll.ticket.domaine;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Sélection « fatale seule » (SPEC §5.6) : la seule sélection PERDU d'un combiné PERDU. */
public final class SelectionsFatales {

    private SelectionsFatales() {
    }

    /**
     * @param resultat donne le résultat d'une sélection
     * @return la sélection fatale seule, ou vide (simple, ticket non perdu, ou plusieurs sélections perdues)
     */
    public static <S> Optional<S> fataleSeule(StatutTicket statut, List<S> selections,
            Function<S, ResultatSelection> resultat) {
        if (statut != StatutTicket.PERDU || selections.size() < 2) {
            return Optional.empty();
        }
        List<S> perdues = selections.stream()
                .filter(s -> resultat.apply(s) == ResultatSelection.PERDU)
                .toList();
        return perdues.size() == 1 ? Optional.of(perdues.getFirst()) : Optional.empty();
    }
}
