package fr.tclrcc.bankroll.commun.api;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/** Page de résultats sérialisée sans exposer {@code PageImpl}. */
public record PageDto<T>(List<T> contenu, int page, int taille, long total, int totalPages) {

    public static <E, T> PageDto<T> de(Page<E> page, Function<E, T> conversion) {
        return new PageDto<>(page.getContent().stream().map(conversion).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
