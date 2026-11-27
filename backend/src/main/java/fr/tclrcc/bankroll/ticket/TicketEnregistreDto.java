package fr.tclrcc.bankroll.ticket;

import java.util.List;

import fr.tclrcc.bankroll.bankroll.DepassementDto;

/** Réponse de la création et de la modification : le ticket et les avertissements non bloquants (mise &gt; 5 unités). */
public record TicketEnregistreDto(TicketDto ticket, List<DepassementDto> avertissements) {
}
