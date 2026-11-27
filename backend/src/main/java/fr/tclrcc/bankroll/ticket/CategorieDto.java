package fr.tclrcc.bankroll.ticket;

public record CategorieDto(Long id, String libelle, int ordre, boolean active) {

    static CategorieDto de(CategorieTicket c) {
        return new CategorieDto(c.getId(), c.getLibelle(), c.getOrdre(), c.isActive());
    }
}
