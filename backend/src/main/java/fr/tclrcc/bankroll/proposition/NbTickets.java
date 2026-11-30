package fr.tclrcc.bankroll.proposition;

/** Nombre de tickets (non annulés) qui contiennent une proposition. */
public record NbTickets(Long propositionId, long nb) {
}
