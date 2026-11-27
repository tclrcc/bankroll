package fr.tclrcc.bankroll.importjournal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import fr.tclrcc.bankroll.commun.api.ServiceExterneException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Client Google testé contre un faux serveur local : la clé RSA est générée par le test (aucun vrai secret), la
 * signature du JWT est vérifiée avec la clé publique.
 */
class GoogleSheetsClientTest {

    private static final String JETON = "jeton-de-test-secret";
    private static final String EMAIL = "bankroll@projet-test.iam.gserviceaccount.com";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    Path dossier;

    private HttpServer serveur;
    private KeyPair cles;
    private Path fichierCompte;
    private final List<String> appelsToken = new CopyOnWriteArrayList<>();
    private final List<String> appelsSheets = new CopyOnWriteArrayList<>();
    private final List<String> autorisations = new CopyOnWriteArrayList<>();
    private volatile int statutSheets = 200;
    private volatile String corpsSheets = "{\"values\": []}";
    private volatile int statutToken = 200;
    private final Instant maintenant = Instant.parse("2026-11-27T12:00:00Z");
    private Clock horloge = Clock.fixed(maintenant, ZoneOffset.UTC);

    @BeforeEach
    void demarrer() throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(2048);
        cles = generateur.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(cles.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";

        serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serveur.createContext("/token", this::token);
        serveur.createContext("/v4/spreadsheets/", this::sheets);
        serveur.start();
        String base = "http://127.0.0.1:" + serveur.getAddress().getPort();

        fichierCompte = dossier.resolve("sa.json");
        Files.writeString(fichierCompte, JSON.writeValueAsString(java.util.Map.of(
                "type", "service_account", "client_email", EMAIL, "private_key", pem, "token_uri", base + "/token")));
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    private GoogleSheetsClient client(String sheetId, String onglet) {
        return new GoogleSheetsClient(new JournalProperties(sheetId, onglet, fichierCompte.toString(),
                "http://127.0.0.1:" + serveur.getAddress().getPort(),
                new JournalProperties.Sync(true, "0 0,30 * * * *", java.time.LocalTime.of(10, 0),
                        java.time.LocalTime.of(1, 0))), horloge);
    }

    @Test
    void lirePlageSignePuisLitLeJournalEnValeursBrutes() {
        corpsSheets = """
                {"range": "Journal!A2:AE3", "majorDimension": "ROWS", "values": [
                  ["11/11/2026", "Tennis", "ATP Stockholm", "Gojo - Humbert", "Gagne au moins 1 set", "Gojo", 1.54,
                   "", "60,0%"],
                  [],
                  ["12/11/2026", "Foot", "L1", "PSG - OM", "Résultat", "PSG", "1,90", true, null, 3]]}
                """;

        List<List<Object>> lignes = client("ID_SHEET", "Journal").lirePlage();

        assertThat(lignes).hasSize(3);
        assertThat(lignes.get(0)).startsWith("11/11/2026", "Tennis");
        assertThat(lignes.get(0).get(6)).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) lignes.get(0).get(6)).isEqualByComparingTo("1.54");
        assertThat(lignes.get(0).get(7)).isEqualTo("");
        assertThat(lignes.get(1)).isEmpty();
        assertThat(lignes.get(2).get(6)).isEqualTo("1,90");
        assertThat(lignes.get(2).get(7)).isEqualTo(true);
        assertThat(lignes.get(2).get(8)).isNull();
        assertThat((BigDecimal) lignes.get(2).get(9)).isEqualByComparingTo("3");

        assertThat(appelsToken).hasSize(1);
        assertThat(appelsSheets).hasSize(1);
        assertThat(autorisations).containsExactly("Bearer " + JETON);
        // plage lue, en lecture seule, valeurs brutes et dates en texte (SPEC §7)
        String requete = appelsSheets.getFirst();
        assertThat(requete).contains("/v4/spreadsheets/ID_SHEET/values/'Journal'!A2:AE");
        assertThat(requete).contains("valueRenderOption=UNFORMATTED_VALUE")
                .contains("dateTimeRenderOption=FORMATTED_STRING");
    }

    @Test
    void lOngletAvecEspacesEtApostropheEstCiteEtEncode() {
        client("ID", "Journal d'été").lirePlage();

        assertThat(appelsSheets.getFirst()).contains("/values/'Journal d''été'!A2:AE");
    }

    @Test
    void leJetonEstReutiliseTantQuIlEstValideEtRenouveleApres() {
        GoogleSheetsClient client = client("ID", "Journal");

        client.lirePlage();
        client.lirePlage();
        assertThat(appelsToken).as("jeton mis en cache").hasSize(1);

        horloge = Clock.fixed(maintenant.plusSeconds(3600), ZoneOffset.UTC);
        GoogleSheetsClient plusTard = client("ID", "Journal");
        plusTard.lirePlage();
        assertThat(appelsToken).hasSize(2);
    }

    @Test
    void erreurDeGoogleSansFuiteDeSecret() {
        statutSheets = 403;
        corpsSheets = "{\"error\": {\"code\": 403, \"message\": \"The caller does not have permission\", "
                + "\"status\": \"PERMISSION_DENIED\"}}";

        assertThatThrownBy(() -> client("ID", "Journal").lirePlage())
                .isInstanceOf(ServiceExterneException.class)
                .hasMessageContaining("403")
                .hasMessageContaining("The caller does not have permission")
                .hasMessageContaining("partagé en Lecteur")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(JETON).doesNotContain("PRIVATE KEY"));
    }

    @Test
    void authentificationRefusee() {
        statutToken = 400;

        assertThatThrownBy(() -> client("ID", "Journal").lirePlage())
                .isInstanceOf(ServiceExterneException.class)
                .hasMessageContaining("400")
                .hasMessageContaining("invalid_grant")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("PRIVATE KEY"));
        assertThat(appelsSheets).isEmpty();
    }

    @Test
    void fichierDeCompteInvalideNeRecopieJamaisSonContenu() throws IOException {
        Files.writeString(fichierCompte, "{\"client_email\": \"x@y.z\", \"private_key\": \"MIIsecretpasunecle\"");

        assertThatThrownBy(() -> client("ID", "Journal").lirePlage())
                .isInstanceOf(ServiceExterneException.class)
                .hasMessageContaining("fichier du compte de service est invalide")
                .hasNoCause()
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("secret").doesNotContain("x@y.z"));

        Files.writeString(fichierCompte, "{\"client_email\": \"x@y.z\", \"private_key\": \"MIIsecretpasunecle\"}");
        assertThatThrownBy(() -> client("ID", "Journal").lirePlage())
                .isInstanceOf(ServiceExterneException.class)
                .hasMessageContaining("invalide")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("secret"));
    }

    @Test
    void configurationManquante() throws IOException {
        assertThat(client("ID", "Journal").configurationManquante()).isEmpty();
        assertThat(client("", "Journal").configurationManquante()).hasValueSatisfying(
                m -> assertThat(m).contains("JOURNAL_SHEET_ID"));

        Files.delete(fichierCompte);
        assertThat(client("ID", "Journal").configurationManquante()).hasValueSatisfying(
                m -> assertThat(m).contains("compte de service"));
    }

    // ---- faux serveur Google ----

    private void token(HttpExchange echange) throws IOException {
        String corps = new String(echange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        appelsToken.add(corps);
        if (statutToken != 200) {
            repondre(echange, statutToken, "{\"error\": \"invalid_grant\", \"error_description\": \"Invalid JWT\"}");
            return;
        }
        List<String> champs = new ArrayList<>(List.of(corps.split("&")));
        assertThat(champs.getFirst()).isEqualTo("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer");
        String jwt = URLDecoder.decode(champs.get(1).substring("assertion=".length()), StandardCharsets.UTF_8);
        try {
            verifierJwt(jwt);
        } catch (Exception | AssertionError e) {
            repondre(echange, 400, "{\"error\": \"invalid_grant\", \"error_description\": \"jwt invalide\"}");
            return;
        }
        repondre(echange, 200, "{\"access_token\": \"" + JETON + "\", \"expires_in\": 3599, \"token_type\": \"Bearer\"}");
    }

    private void verifierJwt(String jwt) throws Exception {
        String[] parties = jwt.split("\\.");
        assertThat(parties).hasSize(3);
        JsonNode entete = JSON.readTree(Base64.getUrlDecoder().decode(parties[0]));
        JsonNode revendications = JSON.readTree(Base64.getUrlDecoder().decode(parties[1]));
        assertThat(entete.path("alg").asString()).isEqualTo("RS256");
        assertThat(revendications.path("iss").asString()).isEqualTo(EMAIL);
        assertThat(revendications.path("scope").asString()).isEqualTo("https://www.googleapis.com/auth/spreadsheets.readonly");
        assertThat(revendications.path("aud").asString()).endsWith("/token");
        assertThat(revendications.path("iat").asLong()).isEqualTo(horloge.instant().getEpochSecond());
        assertThat(revendications.path("exp").asLong()).isEqualTo(horloge.instant().getEpochSecond() + 3600);
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify(cles.getPublic());
        signature.update((parties[0] + "." + parties[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(signature.verify(Base64.getUrlDecoder().decode(parties[2]))).isTrue();
    }

    private void sheets(HttpExchange echange) throws IOException {
        appelsSheets.add(URLDecoder.decode(echange.getRequestURI().toString(), StandardCharsets.UTF_8));
        autorisations.add(echange.getRequestHeaders().getFirst("Authorization"));
        repondre(echange, statutSheets, corpsSheets);
    }

    private static void repondre(HttpExchange echange, int statut, String corps) throws IOException {
        byte[] octets = corps.getBytes(StandardCharsets.UTF_8);
        echange.getResponseHeaders().add("Content-Type", "application/json");
        echange.sendResponseHeaders(statut, octets.length);
        echange.getResponseBody().write(octets);
        echange.close();
    }
}
