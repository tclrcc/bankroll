package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;
import java.time.LocalDate;

import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;

public record MouvementDto(Long id, LocalDate date, TypeMouvement type, BigDecimal montant, String commentaire) {

    static MouvementDto de(Mouvement m) {
        return new MouvementDto(m.getId(), m.getDate(), m.getType(), m.getMontant(), m.getCommentaire());
    }
}
