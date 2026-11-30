package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;

/**
 * « Qui fait tomber mes combinés » (SPEC §5.6) pour une valeur : nombre de fois où une sélection de cette valeur était
 * la seule perdue d'un combiné PERDU.
 *
 * @param nbEnCombine sélections GAGNE ou PERDU de cette valeur dans les combinés réglés
 * @param taux        {@code nbFatales / nbEnCombine} (ratio)
 */
public record LigneFatales(String cle, int nbFatales, int nbEnCombine, BigDecimal taux) {
}
