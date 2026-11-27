package fr.tclrcc.bankroll.bankroll.domaine;

import java.util.List;

/** Issue du cadre de mise pour un enregistrement (SPEC §6). */
public sealed interface Decision {

    /**
     * Enregistrement possible.
     *
     * @param depassementLimite vrai si Tony a accepté de dépasser une limite bloquante
     * @param motif             motif saisi, présent si {@code depassementLimite}
     * @param avertissements    avertissements non bloquants à afficher (mise &gt; 5 unités)
     */
    record Autorisee(boolean depassementLimite, String motif, List<Depassement> avertissements) implements Decision {
        public Autorisee {
            avertissements = List.copyOf(avertissements);
        }
    }

    /** Enregistrement refusé : case « Je dépasse volontairement ma limite » non cochée ou motif vide. */
    record Refusee(List<Depassement> bloquants) implements Decision {
        public Refusee {
            bloquants = List.copyOf(bloquants);
        }
    }
}
