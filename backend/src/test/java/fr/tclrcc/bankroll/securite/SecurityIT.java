package fr.tclrcc.bankroll.securite;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import fr.tclrcc.bankroll.AbstractIntegrationTest;
import fr.tclrcc.bankroll.TestHttpClient;

class SecurityIT extends AbstractIntegrationTest {

    private static final AtomicInteger IP_SEQUENCE = new AtomicInteger(10);

    /** Une IP différente par client pour que la limitation des tentatives n'interfère pas entre tests. */
    private TestHttpClient newClient() {
        return client("192.0.2." + IP_SEQUENCE.getAndIncrement());
    }

    @Test
    void healthEstPublicEtSansDetail() {
        HttpResponse<String> response = newClient().get("/bankroll/api/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
    }

    static Stream<Arguments> routesApiProtegees() {
        return Stream.of("GET", "POST", "PUT", "PATCH", "DELETE")
                .flatMap(method -> Stream.of("/bankroll/api", "/bankroll/api/auth/me", "/bankroll/api/tickets",
                                "/bankroll/api/inconnu/42", "/bankroll/api/env", "/bankroll/api/auth/logout")
                        .map(path -> Arguments.of(method, path)));
    }

    @ParameterizedTest(name = "{0} {1} → 401")
    @MethodSource("routesApiProtegees")
    void touteAutreRouteApiRenvoie401SansSession(String method, String path) {
        HttpResponse<String> response = newClient().send(method, path, Map.of());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/problem+json"));
        assertThat(response.body()).contains("\"status\":401");
    }

    @Test
    void la401DeLEntryPointConserveLeSetCookieXsrf() {
        HttpResponse<String> response = newClient().get("/bankroll/api/auth/me");

        assertThat(response.statusCode()).isEqualTo(401);
        List<String> xsrf = TestHttpClient.setCookieHeaders(response, "XSRF-TOKEN");
        assertThat(xsrf).hasSize(1);
        assertThat(xsrf.getFirst()).doesNotContainIgnoringCase("HttpOnly").containsIgnoringCase("SameSite=Lax")
                .contains("Path=/bankroll");
    }

    @Test
    void parcoursReelDeConnexionAvecCsrf() {
        TestHttpClient browser = newClient();

        HttpResponse<String> shell = browser.get("/bankroll/");
        assertThat(shell.statusCode()).isEqualTo(200);

        HttpResponse<String> me = browser.get("/bankroll/api/auth/me");
        assertThat(me.statusCode()).isEqualTo(401);

        String xsrf = browser.cookie("XSRF-TOKEN");
        assertThat(xsrf).as("cookie XSRF-TOKEN reçu").isNotBlank();

        HttpResponse<String> login = browser.postForm("/bankroll/api/auth/login",
                Map.of("username", USER, "password", PASSWORD, "remember-me", "true"),
                Map.of("X-XSRF-TOKEN", xsrf));
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.body()).isEqualTo("{\"utilisateur\":\"tony\"}");

        assertThat(TestHttpClient.setCookieHeaders(login, "JSESSIONID")).singleElement().satisfies(c ->
                assertThat(c).containsIgnoringCase("HttpOnly").containsIgnoringCase("Secure")
                        .containsIgnoringCase("SameSite=Lax"));
        assertThat(TestHttpClient.setCookieHeaders(login, "remember-me")).singleElement().satisfies(c ->
                assertThat(c).contains("Max-Age=2592000").containsIgnoringCase("HttpOnly")
                        .containsIgnoringCase("Secure").containsIgnoringCase("SameSite=Lax"));
        assertThat(browser.cookie("XSRF-TOKEN")).as("jeton CSRF renouvelé après connexion")
                .isNotBlank().isNotEqualTo(xsrf);

        HttpResponse<String> meAfter = browser.get("/bankroll/api/auth/me");
        assertThat(meAfter.statusCode()).isEqualTo(200);
        assertThat(meAfter.body()).isEqualTo("{\"utilisateur\":\"tony\"}");
    }

    @Test
    void connexionSansJetonCsrfRefusee() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");

        HttpResponse<String> login = browser.postForm("/bankroll/api/auth/login",
                Map.of("username", USER, "password", PASSWORD), Map.of());

        assertThat(login.statusCode()).isEqualTo(403);
        assertThat(browser.get("/bankroll/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void connexionAvecJetonCsrfFalsifieRefusee() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");

        HttpResponse<String> login = browser.postForm("/bankroll/api/auth/login",
                Map.of("username", USER, "password", PASSWORD), Map.of("X-XSRF-TOKEN", UUID.randomUUID().toString()));

        assertThat(login.statusCode()).isEqualTo(403);
    }

    @Test
    void mauvaisMotDePasseRenvoie401PuisLa6eTentativeEstBloquee() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");

        for (int i = 0; i < 5; i++) {
            HttpResponse<String> failure = login(browser, "mauvais", false);
            assertThat(failure.statusCode()).isEqualTo(401);
            assertThat(failure.body()).contains("Identifiant ou mot de passe incorrect");
        }

        HttpResponse<String> blocked = login(browser, PASSWORD, false);
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.headers().firstValue("Retry-After")).hasValueSatisfying(
                v -> assertThat(Long.parseLong(v)).isBetween(1L, 900L));
        assertThat(browser.get("/bankroll/api/auth/me").statusCode()).isEqualTo(401);

        TestHttpClient otherIp = newClient();
        otherIp.get("/bankroll/api/health");
        assertThat(login(otherIp, PASSWORD, false).statusCode()).isEqualTo(200);
    }

    @Test
    void cookieRememberMeSeulSuffitPourEtreAuthentifie() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");
        assertThat(login(browser, PASSWORD, true).statusCode()).isEqualTo(200);
        String rememberMe = browser.cookie("remember-me");
        assertThat(rememberMe).isNotBlank();

        TestHttpClient phoneAfterRestart = newClient();
        phoneAfterRestart.setCookie("remember-me", rememberMe);

        HttpResponse<String> me = phoneAfterRestart.get("/bankroll/api/auth/me");
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(phoneAfterRestart.cookie("JSESSIONID")).as("nouvelle session ouverte").isNotBlank();
    }

    @Test
    void sansRememberMeAucunCookieDeLongueDuree() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");

        HttpResponse<String> login = login(browser, PASSWORD, false);

        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(TestHttpClient.setCookieHeaders(login, "remember-me")).isEmpty();
    }

    @Test
    void cookieRememberMeFalsifieRefuse() {
        TestHttpClient browser = newClient();
        browser.setCookie("remember-me", "dG9ueToyMDAwMDAwMDAwMDAwOlNIQTI1NjpmYXV4");

        assertThat(browser.get("/bankroll/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void deconnexionInvalideSessionEtRememberMe() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");
        login(browser, PASSWORD, true);
        browser.get("/bankroll/api/auth/me");

        HttpResponse<String> logout = browser.send("POST", "/bankroll/api/auth/logout",
                Map.of("X-XSRF-TOKEN", browser.cookie("XSRF-TOKEN")));

        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(browser.cookie("remember-me")).isNull();
        assertThat(browser.get("/bankroll/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void authentifieUneRouteApiInconnueRenvoie404EtPasIndexHtml() {
        TestHttpClient browser = newClient();
        browser.get("/bankroll/api/health");
        login(browser, PASSWORD, false);

        for (String path : List.of("/bankroll/api/inconnu", "/bankroll/api/env", "/bankroll/api/beans")) {
            HttpResponse<String> response = browser.get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(404);
            assertThat(response.body()).doesNotContain("index-de-test");
        }
    }

    @Test
    void actuatorNEstPasExposeAilleursQueSurApiHealth() {
        HttpResponse<String> response = newClient().get("/bankroll/actuator/health");

        assertThat(response.body()).doesNotContain("\"status\"");
    }

    private static HttpResponse<String> login(TestHttpClient browser, String password, boolean rememberMe) {
        return browser.postForm("/bankroll/api/auth/login",
                Map.of("username", USER, "password", password, "remember-me", Boolean.toString(rememberMe)),
                Map.of("X-XSRF-TOKEN", browser.cookie("XSRF-TOKEN")));
    }
}
