package fr.tclrcc.bankroll.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import fr.tclrcc.bankroll.AbstractIntegrationTest;

class SpaFallbackIT extends AbstractIntegrationTest {

    @ParameterizedTest(name = "{0} → index.html")
    @ValueSource(strings = {"/bankroll/", "/bankroll/index.html", "/bankroll/connexion", "/bankroll/historique",
            "/bankroll/tickets/12/modifier"})
    void lesRoutesAngularRenvoientIndexHtmlSansConnexion(String path) {
        HttpResponse<String> response = client("198.51.100.20").get(path);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("index-de-test");
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("text/html"));
    }

    @ParameterizedTest(name = "{0} → 404")
    @ValueSource(strings = {"/bankroll/main-ABCDEF.js", "/bankroll/icons/absente.png"})
    void unFichierStatiqueAbsentRenvoie404(String path) {
        HttpResponse<String> response = client("198.51.100.21").get(path);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain("index-de-test");
    }

    @Test
    void leManifestePwaEstServiAvecLeBonTypeMime() {
        HttpResponse<String> response = client("198.51.100.22").get("/bankroll/manifest.webmanifest");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/manifest+json"));
    }
}
