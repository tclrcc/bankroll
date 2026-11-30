package fr.tclrcc.bankroll.ticket;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;

/**
 * Filtres de l'historique (SPEC §8). La période porte sur la journée de jeu, bornes incluses ; le sport est
 * celui d'au moins une sélection du ticket. {@code freebet} : {@code false} écarte les tickets freebet (mise par
 * défaut), {@code true} ne garde qu'eux, null les garde tous.
 */
record FiltreTickets(LocalDate du, LocalDate au, Long categorieId, StatutTicket statut, String sport,
        Origine origine, Boolean freebet) {

    Specification<Ticket> specification() {
        return (root, query, cb) -> {
            List<Predicate> predicats = new ArrayList<>();
            if (du != null) {
                predicats.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("journeeJeu"), du));
            }
            if (au != null) {
                predicats.add(cb.lessThanOrEqualTo(root.<LocalDate>get("journeeJeu"), au));
            }
            if (categorieId != null) {
                predicats.add(cb.equal(root.get("categorie").get("id"), categorieId));
            }
            if (statut != null) {
                predicats.add(cb.equal(root.get("statut"), statut));
            }
            if (origine != null) {
                predicats.add(cb.equal(root.get("origine"), origine));
            }
            if (freebet != null) {
                predicats.add(cb.equal(root.get("freebet"), freebet));
            }
            if (sport != null && !sport.isBlank()) {
                Subquery<Long> sousRequete = query.subquery(Long.class);
                var selection = sousRequete.from(Selection.class);
                sousRequete.select(selection.<Long>get("id")).where(
                        cb.equal(selection.get("ticket"), root),
                        cb.equal(cb.lower(selection.<String>get("sport")), sport.strip().toLowerCase()));
                predicats.add(cb.exists(sousRequete));
            }
            return cb.and(predicats.toArray(new Predicate[0]));
        };
    }
}
