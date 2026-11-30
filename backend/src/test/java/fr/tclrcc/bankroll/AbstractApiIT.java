package fr.tclrcc.bankroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.jayway.jsonpath.JsonPath;

import fr.tclrcc.bankroll.importjournal.JournalSheetsClient;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.PropositionRepository;
import fr.tclrcc.bankroll.proposition.domaine.CleStable;
import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;

/**
 * Base des tests d'API : navigateur de test connecté (session + CSRF réels), base remise à zéro avant et après
 * chaque test (catégories initiales rétablies).
 */
public abstract class AbstractApiIT extends AbstractIntegrationTest {

    protected static final String BASE = "/bankroll/api";

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PropositionRepository propositions;
    /** Google Sheets n'est jamais appelé en test : le client est remplacé par un mock (réinitialisé à chaque test). */
    @MockitoBean
    protected JournalSheetsClient sheets;

    private TestHttpClient browser;

    @BeforeEach
    void connecter() {
        nettoyer();
        browser = client("10.9.9.9");
        browser.get(BASE + "/health");
        HttpResponse<String> login = browser.postForm(BASE + "/auth/login",
                Map.of("username", USER, "password", PASSWORD), Map.of("X-XSRF-TOKEN", browser.cookie("XSRF-TOKEN")));
        assertThat(login.statusCode()).isEqualTo(200);
    }

    @AfterEach
    void nettoyer() {
        jdbc.execute("TRUNCATE selection, ticket, proposition, mouvement, parametres, rapport_import RESTART IDENTITY CASCADE");
        jdbc.execute("DELETE FROM categorie_ticket");
        jdbc.execute("""
                INSERT INTO categorie_ticket (libelle, ordre) VALUES
                ('Confiance', 1), ('Phare', 2), ('Fun', 3), ('Giga fun', 4), ('Pour vibrer', 5),
                ('Ticket global', 6), ('Joueurs / buteurs', 7), ('Scores exacts', 8), ('Simple belle cote', 9),
                ('Autre', 10)""");
    }

    protected Rep get(String chemin) {
        return new Rep(browser.get(BASE + chemin));
    }

    protected Rep post(String chemin, String json) {
        return envoyer("POST", chemin, json);
    }

    protected Rep put(String chemin, String json) {
        return envoyer("PUT", chemin, json);
    }

    protected Rep delete(String chemin) {
        return envoyer("DELETE", chemin, null);
    }

    /** Envoi d'un corps brut (image), avec la session et le jeton CSRF. */
    protected Rep postOctets(String chemin, String contentType, byte[] corps) {
        return new Rep(browser.sendBytes("POST", BASE + chemin, contentType, corps,
                Map.of("X-XSRF-TOKEN", browser.cookie("XSRF-TOKEN"))));
    }

    /** Idem, sans jeton CSRF. */
    protected Rep postOctetsSansCsrf(String chemin, String contentType, byte[] corps) {
        return new Rep(browser.sendBytes("POST", BASE + chemin, contentType, corps, Map.of()));
    }

    private Rep envoyer(String methode, String chemin, String json) {
        return new Rep(browser.sendJson(methode, BASE + chemin, json,
                Map.of("X-XSRF-TOKEN", browser.cookie("XSRF-TOKEN"))));
    }

    /** Insère une proposition « Principal » du journal et renvoie son id. */
    protected long proposition(String date, String sport, String match, String marche, String choix, String cote,
            int ligne) {
        PropositionLue lue = new PropositionLue(LocalDate.parse(date), sport, "Compétition", match, marche, choix,
                new BigDecimal(cote), ResultatProposition.EN_ATTENTE, null, null, null, "Principal", "✅", "Skill v3",
                "Résultat", ligne);
        return propositions.save(new Proposition(CleStable.base(lue.identite()), lue, Instant.now())).getId();
    }

    /** Résultat du journal : GAGNE, PERDU, REMBOURSE ou EN_ATTENTE. */
    protected void resultatProposition(long propositionId, String resultat) {
        jdbc.update("UPDATE proposition SET resultat = ? WHERE id = ?", resultat, propositionId);
    }

    /** Remplace les colonnes Statut, Niveau du pari, Version skill et Famille d'une proposition du journal. */
    protected void caracteriserProposition(long propositionId, String statut, String niveauPari, String versionSkill,
            String famille) {
        jdbc.update("UPDATE proposition SET statut_proposition = ?, niveau_pari = ?, version_skill = ?, famille = ? "
                + "WHERE id = ?", statut, niveauPari, versionSkill, famille, propositionId);
    }

    protected void retirerDuJournal(long propositionId) {
        jdbc.update("UPDATE proposition SET vue_au_dernier_import = false WHERE id = ?", propositionId);
    }

    protected Long idCategorie(String libelle) {
        return jdbc.queryForObject("SELECT id FROM categorie_ticket WHERE libelle = ?", Long.class, libelle);
    }

    protected void configurer() {
        configurer("FIXE", "5.00", "");
    }

    /** @param limites fragment JSON supplémentaire, ex. {@code , "plafondSoiree": 30} */
    protected void configurer(String modeUnite, String valeurUnite, String limites) {
        Rep r = put("/parametres", """
                {"capitalInitial": 200, "dateDebut": "2026-01-01", "modeUnite": "%s", "valeurUnite": %s %s}
                """.formatted(modeUnite, valeurUnite, limites));
        assertThat(r.statut()).isEqualTo(200);
    }

    /** Ticket simple perso. */
    protected static String simple(String datePose, long categorieId, String mise, String cote, String extras) {
        return """
                {"datePose": %s, "categorieId": %d, "mise": %s, "coteFinale": %s %s,
                 "selections": [{"sport": "Foot", "match": "PSG - OM", "marche": "Résultat", "choix": "PSG", "cote": %s}]}
                """.formatted(datePose == null ? "null" : "\"" + datePose + "\"", categorieId, mise, cote, extras, cote);
    }

    protected Rep creerSimple(String datePose, String mise, String cote) {
        return post("/tickets", simple(datePose, idCategorie("Confiance"), mise, cote, ""));
    }

    public static final class Rep {
        private final HttpResponse<String> reponse;

        Rep(HttpResponse<String> reponse) {
            this.reponse = reponse;
        }

        public int statut() {
            return reponse.statusCode();
        }

        public String corps() {
            return reponse.body();
        }

        public String entete(String nom) {
            return reponse.headers().firstValue(nom).orElse(null);
        }

        public <T> T lire(String chemin) {
            return JsonPath.read(reponse.body(), chemin);
        }

        public String texte(String chemin) {
            Object valeur = JsonPath.read(reponse.body(), chemin);
            return valeur == null ? null : String.valueOf(valeur);
        }

        /** Montant lu sans passer par un double. */
        public BigDecimal montant(String chemin) {
            String texte = texte(chemin);
            return texte == null ? null : new BigDecimal(texte);
        }

        public Rep attendu(int statut) {
            assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(statut);
            return this;
        }

        /** 4xx : la réponse est bien un ProblemDetail. */
        public Rep problem(int statut) {
            attendu(statut);
            assertThat(entete("Content-Type")).startsWith("application/problem+json");
            assertThat(this.<Integer>lire("$.status")).isEqualTo(statut);
            return this;
        }
    }
}
