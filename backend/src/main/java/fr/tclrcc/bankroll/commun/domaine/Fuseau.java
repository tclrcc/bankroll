package fr.tclrcc.bankroll.commun.domaine;

import java.time.ZoneId;

/** Fuseau de référence de l'appli (SPEC §2). */
public final class Fuseau {

    public static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private Fuseau() {
    }
}
