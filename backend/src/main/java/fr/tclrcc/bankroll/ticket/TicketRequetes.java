package fr.tclrcc.bankroll.ticket;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import fr.tclrcc.bankroll.ticket.domaine.Ressenti;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class TicketRequetes {

    private TicketRequetes() {
    }

    /**
     * Sélection d'un nouveau ticket. Liée à une proposition ({@code propositionId}) : sport, compétition, match,
     * marché, choix et famille sont copiés de la proposition (snapshot, SPEC §4.4) et {@code cote} reprend celle de
     * la proposition si elle est omise ; la cote enregistrée est celle réellement prise, la cote du journal est
     * conservée à part (SPEC §4.4). Sans {@code propositionId} (sélection perso), match, marché, choix et cote sont
     * requis. {@code remplacant} : variante « ou son remplaçant » (le serveur ajoute le suffixe au choix).
     */
    public record Selection(
            Long propositionId,
            @Size(max = 100) String sport,
            @Size(max = 200) String competition,
            @Size(max = 200) String match,
            @Size(max = 200) String marche,
            @Size(max = 200) String choix,
            @DecimalMin("1.01") BigDecimal cote,
            @Size(max = 100) String famille,
            Instant dateMatch,
            Boolean remplacant) {
    }

    /**
     * @param datePose   par défaut : maintenant
     * @param coteFinale par défaut : produit des cotes des sélections, arrondi à 2 décimales (SPEC §5.4)
     * @param depassementAccepte « Je dépasse volontairement ma limite » ; exige un {@code motifDepassement}
     */
    public record Creation(
            Instant datePose,
            @NotNull Long categorieId,
            @NotNull @Positive BigDecimal mise,
            boolean freebet,
            @DecimalMin("1.01") BigDecimal coteFinale,
            boolean boost,
            Ressenti ressenti,
            String note,
            boolean depassementAccepte,
            @Size(max = 500) String motifDepassement,
            @NotEmpty List<@NotNull @Valid Selection> selections) {
    }

    /**
     * Sélection d'une modification : {@code id} d'une sélection existante du ticket (champs null = inchangés), ou
     * absent pour en ajouter une (mêmes règles qu'à la création). {@code remplacant} null : inchangé.
     */
    public record SelectionModifiee(
            Long id,
            Long propositionId,
            @Size(max = 100) String sport,
            @Size(max = 200) String competition,
            @Size(max = 200) String match,
            @Size(max = 200) String marche,
            @Size(max = 200) String choix,
            @DecimalMin("1.01") BigDecimal cote,
            @Size(max = 100) String famille,
            Instant dateMatch,
            Boolean remplacant) {
    }

    /**
     * Modification d'un ticket. {@code selections} absent : sélections inchangées ; présent : c'est la liste complète
     * dans le nouvel ordre (une sélection existante non listée est supprimée, au moins une).
     * Si la mise augmente ou si la journée de jeu change sur un ticket non freebet, le cadre de mise est revérifié
     * (le ticket lui-même exclu) : même mécanisme {@code depassementAccepte} + {@code motifDepassement}.
     */
    public record Modification(
            @NotNull Instant datePose,
            @NotNull Long categorieId,
            @NotNull @Positive BigDecimal mise,
            boolean freebet,
            @NotNull @DecimalMin("1.01") BigDecimal coteFinale,
            boolean boost,
            Ressenti ressenti,
            String note,
            boolean depassementAccepte,
            @Size(max = 500) String motifDepassement,
            @Size(min = 1) List<@NotNull @Valid SelectionModifiee> selections) {
    }

    public record Resultat(@NotNull ResultatSelection resultat) {
    }

    public record CashOut(@NotNull @PositiveOrZero BigDecimal montant) {
    }

    /** {@code gainCredite} null efface le montant saisi. */
    public record GainCredite(@PositiveOrZero BigDecimal gainCredite) {
    }
}
