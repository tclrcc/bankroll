package fr.tclrcc.bankroll.bankroll.domaine;

import java.math.BigDecimal;

/** Limites configurées dans les paramètres (SPEC §4.1). Une limite null n'est pas appliquée. */
public record LimitesMise(BigDecimal plafondSoiree, BigDecimal stopLossHebdo, BigDecimal stopLossMensuel,
        BigDecimal budgetDepotMensuel) {

    public static final LimitesMise AUCUNE = new LimitesMise(null, null, null, null);

    public LimitesMise {
        verifierPositif("plafondSoiree", plafondSoiree);
        verifierPositif("stopLossHebdo", stopLossHebdo);
        verifierPositif("stopLossMensuel", stopLossMensuel);
        verifierPositif("budgetDepotMensuel", budgetDepotMensuel);
    }

    private static void verifierPositif(String nom, BigDecimal valeur) {
        if (valeur != null && valeur.signum() <= 0) {
            throw new IllegalArgumentException(nom + " doit être > 0 : " + valeur);
        }
    }
}
