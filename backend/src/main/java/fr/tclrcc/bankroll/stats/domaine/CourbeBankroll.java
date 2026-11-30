package fr.tclrcc.bankroll.stats.domaine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;

import fr.tclrcc.bankroll.bankroll.domaine.CalculBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;

/**
 * Courbe de bankroll (SPEC §8) : la bankroll de SPEC §5.5 (freebets et mouvements compris) en fin de chaque journée
 * ayant un mouvement ou un ticket réglé.
 *
 * @param depart bankroll juste avant la première journée de la période
 */
public record CourbeBankroll(BigDecimal depart, List<Point> points) {

    public record Point(LocalDate date, BigDecimal bankroll) {
    }

    /** Sans date de début de suivi : sans période, la courbe part du premier événement. */
    public static CourbeBankroll calculer(BigDecimal capitalInitial, List<MouvementBankroll> mouvements,
            List<TicketBankroll> tickets, LocalDate du, LocalDate au) {
        return calculer(capitalInitial, mouvements, tickets, null, du, au);
    }

    /**
     * @param dateDebut début du suivi (parametres.dateDebut) ; sans période, la courbe part de là avec le capital
     *                  initial ; null : elle part du premier événement
     * @param du        début de la période (journée de jeu) ; null : {@code dateDebut}, à défaut la première journée
     *                  ayant un événement
     * @param au        fin de la période ; null : sans borne
     */
    public static CourbeBankroll calculer(BigDecimal capitalInitial, List<MouvementBankroll> mouvements,
            List<TicketBankroll> tickets, LocalDate dateDebut, LocalDate du, LocalDate au) {
        TreeSet<LocalDate> jours = new TreeSet<>();
        mouvements.forEach(m -> jours.add(m.date()));
        tickets.stream().filter(TicketBankroll::estRegle).forEach(t -> jours.add(t.journeeJeu()));
        LocalDate debut = du != null ? du : dateDebut != null ? dateDebut : jours.isEmpty() ? null : jours.first();
        BigDecimal depart = debut == null ? CalculBankroll.bankrollCourante(capitalInitial, List.of(), List.of())
                : CalculBankroll.bankrollAvant(debut, capitalInitial, mouvements, tickets);
        List<Point> points = jours.stream()
                .filter(j -> PerimetreStats.dansLaPeriode(j, debut, au))
                .map(j -> new Point(j,
                        CalculBankroll.bankrollAvant(j.plusDays(1), capitalInitial, mouvements, tickets)))
                .toList();
        return new CourbeBankroll(depart, points);
    }
}
