package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import fr.tclrcc.bankroll.capture.domaine.ControlesCapture.Etat;

/**
 * Met d'accord les lectures d'une même capture (SPEC §13) : garde la meilleure, lève les doutes confirmés par l'autre
 * lecture ou par un contrôle de cote, et signale les champs sur lesquels elles se contredisent.
 */
public final class ConsolidationLectures {

    private static final List<Champ> CHAMPS_SELECTION = List.of(Champ.MATCH, Champ.MARCHE, Champ.CHOIX, Champ.COTE);
    private static final List<Champ> CHAMPS_TICKET = List.of(Champ.COTE_TOTALE, Champ.MISE, Champ.GAINS_POSSIBLES);

    /** Du meilleur au moins bon : sélections manquantes, champs absents, contrôles en échec, doutes. */
    private static final Comparator<TicketLu> QUALITE = Comparator
            .comparingInt(ConsolidationLectures::ecartNombre)
            .thenComparingLong(t -> nbDoutes(t, Doute.ABSENT))
            .thenComparingInt(ConsolidationLectures::controlesEnEchec)
            .thenComparingLong(t -> nbDoutes(t, null));

    private ConsolidationLectures() {
    }

    /** Lecture complète, sans doute et dont les contrôles ne signalent rien : inutile d'en tenter une autre. */
    public static boolean estSure(TicketLu ticket) {
        return ticket != null && ecartNombre(ticket) == 0 && nbDoutes(ticket, null) == 0
                && controlesEnEchec(ticket) == 0;
    }

    /**
     * Lève les réparations confirmées par un contrôle : les cotes si leur produit donne la cote totale ; la mise, les
     * gains et la cote totale si mise × cote = gains.
     */
    public static TicketLu confirmerParControles(TicketLu ticket) {
        boolean cotesConfirmees = ControlesCapture.coteTotale(ticket) == Etat.OK;
        boolean gainsConfirmes = ControlesCapture.gains(ticket) == Etat.OK;
        boolean simple = ticket.type() == TypeTicketLu.SIMPLE && ticket.selections().size() == 1;

        Map<Champ, Doute> doutes = copie(ticket.doutes());
        if (gainsConfirmes) {
            doutes.values().removeIf(d -> d == Doute.REPARATION);
        } else if (cotesConfirmees) {
            doutes.remove(Champ.COTE_TOTALE, Doute.REPARATION);
        }
        List<SelectionLue> selections = ticket.selections();
        if (cotesConfirmees || (simple && gainsConfirmes)) {
            selections = selections.stream().map(s -> {
                Map<Champ, Doute> d = copie(s.doutes());
                d.remove(Champ.COTE, Doute.REPARATION);
                return s.avecDoutes(d);
            }).toList();
        }
        return ticket.avec(selections, doutes);
    }

    /** @param premiere null si la lecture n'a rien donné (idem {@code seconde}) ; null si aucune n'a abouti */
    public static TicketLu consolider(TicketLu premiere, TicketLu seconde) {
        if (premiere == null || seconde == null) {
            return premiere != null ? premiere : seconde;
        }
        boolean garderPremiere = QUALITE.compare(premiere, seconde) <= 0;
        TicketLu retenue = garderPremiere ? premiere : seconde;
        TicketLu autre = garderPremiere ? seconde : premiere;
        if (retenue.selections().size() != autre.selections().size()) {
            // Les sélections ne se correspondent pas une à une : la comparaison n'aurait pas de sens.
            return retenue;
        }
        List<SelectionLue> selections = new ArrayList<>();
        for (int i = 0; i < retenue.selections().size(); i++) {
            SelectionLue s = retenue.selections().get(i);
            SelectionLue t = autre.selections().get(i);
            selections.add(s.avecDoutes(comparer(CHAMPS_SELECTION, s.doutes(), s::valeur, t::valeur)));
        }
        return retenue.avec(selections,
                comparer(CHAMPS_TICKET, retenue.doutes(), retenue::valeur, autre::valeur));
    }

    private static Map<Champ, Doute> comparer(List<Champ> champs, Map<Champ, Doute> doutes,
            Function<Champ, Object> retenue, Function<Champ, Object> autre) {
        Map<Champ, Doute> resultat = copie(doutes);
        for (Champ champ : champs) {
            Object a = retenue.apply(champ);
            Object b = autre.apply(champ);
            if (a != null && b != null && memeValeur(a, b)) {
                resultat.remove(champ, Doute.CONFIANCE);
            } else if (a != null && b != null) {
                resultat.putIfAbsent(champ, Doute.CONFIANCE);
            }
        }
        return resultat;
    }

    private static boolean memeValeur(Object a, Object b) {
        return a instanceof BigDecimal x && b instanceof BigDecimal y ? x.compareTo(y) == 0 : Objects.equals(a, b);
    }

    private static int ecartNombre(TicketLu ticket) {
        return ticket.nbAnnonce() == null ? 0 : Math.abs(ticket.nbAnnonce() - ticket.selections().size());
    }

    private static int controlesEnEchec(TicketLu ticket) {
        return (ControlesCapture.coteTotale(ticket) == Etat.ECART ? 1 : 0)
                + (ControlesCapture.gains(ticket) == Etat.ECART ? 1 : 0);
    }

    /** @param type null : tous les doutes */
    private static long nbDoutes(TicketLu ticket, Doute type) {
        return ticket.doutes().values().stream().filter(d -> type == null || d == type).count()
                + ticket.selections().stream().flatMap(s -> s.doutes().values().stream())
                        .filter(d -> type == null || d == type).count();
    }

    private static Map<Champ, Doute> copie(Map<Champ, Doute> doutes) {
        Map<Champ, Doute> copie = new EnumMap<>(Champ.class);
        copie.putAll(doutes);
        return copie;
    }
}
