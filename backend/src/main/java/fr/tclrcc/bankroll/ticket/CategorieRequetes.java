package fr.tclrcc.bankroll.ticket;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CategorieRequetes {

    private CategorieRequetes() {
    }

    public record Creation(@NotBlank @Size(max = 60) String libelle) {
    }

    /** Renommer, désactiver ou réactiver. */
    public record Modification(@NotBlank @Size(max = 60) String libelle, @NotNull Boolean active) {
    }

    /** Tous les identifiants, dans le nouvel ordre. */
    public record Ordre(@NotEmpty List<@NotNull Long> ids) {
    }
}
