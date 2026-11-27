package fr.tclrcc.bankroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** CLAUDE.md : le calcul métier vit dans des classes sans aucun import Spring/JPA. */
class DomaineSansFrameworkTest {

    private static final List<String> INTERDITS = List.of(
            "import org.springframework", "import jakarta.", "import org.hibernate", "import static org.springframework");

    @Test
    void lesPaquetsDomaineNImportentNiSpringNiJpa() throws IOException {
        List<Path> sources;
        try (Stream<Path> fichiers = Files.walk(Path.of("src/main/java"))) {
            sources = fichiers
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toString().replace('\\', '/').contains("/domaine/"))
                    .toList();
        }
        assertThat(sources).hasSizeGreaterThan(20);

        for (Path source : sources) {
            List<String> imports = Files.readAllLines(source).stream()
                    .map(String::strip)
                    .filter(ligne -> INTERDITS.stream().anyMatch(ligne::startsWith))
                    .toList();
            assertThat(imports).as("imports interdits dans %s", source).isEmpty();
        }
    }
}
