package fr.tclrcc.bankroll.importjournal;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import fr.tclrcc.bankroll.commun.api.ServiceExterneException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Client Google Sheets en lecture seule, sans bibliothèque Google : JWT RS256 signé avec la clé du compte de service
 * (fichier monté en {@code /run/secrets/google-sa.json}), échangé contre un jeton {@code spreadsheets.readonly}, puis
 * {@code values.get}. Ni la clé ni le jeton ne sont jamais journalisés ni renvoyés dans un message d'erreur.
 */
@Component
class GoogleSheetsClient implements JournalSheetsClient {

    static final String PORTEE = "https://www.googleapis.com/auth/spreadsheets.readonly";
    private static final String TOKEN_URI_PAR_DEFAUT = "https://oauth2.googleapis.com/token";
    private static final String PLAGE = "A2:AE";
    private static final Duration DELAI = Duration.ofSeconds(30);
    private static final Logger LOG = LoggerFactory.getLogger(GoogleSheetsClient.class);

    private final JournalProperties proprietes;
    private final Clock horloge;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    private Jeton jeton;

    GoogleSheetsClient(JournalProperties proprietes, Clock horloge) {
        this.proprietes = proprietes;
        this.horloge = horloge;
    }

    @Override
    public Optional<String> configurationManquante() {
        if (proprietes.sheetId().isBlank()) {
            return Optional.of("JOURNAL_SHEET_ID n'est pas renseigné.");
        }
        if (!Files.isReadable(Path.of(proprietes.credentialsFile()))) {
            return Optional.of("Le fichier du compte de service (" + proprietes.credentialsFile()
                    + ") est absent ou illisible.");
        }
        return Optional.empty();
    }

    @Override
    public List<List<Object>> lirePlage() {
        String jetonAcces = jetonAcces();
        String plage = "'" + proprietes.tab().replace("'", "''") + "'!" + PLAGE;
        String url = proprietes.sheetsBaseUrl() + "/v4/spreadsheets/" + encoder(proprietes.sheetId()) + "/values/"
                + encoder(plage)
                + "?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING&majorDimension=ROWS";
        HttpResponse<String> reponse = envoyer(HttpRequest.newBuilder(URI.create(url)).timeout(DELAI)
                .header("Authorization", "Bearer " + jetonAcces).GET().build(), "Google Sheets");
        if (reponse.statusCode() != 200) {
            throw new ServiceExterneException(messageHttp("Google Sheets", reponse));
        }
        return lignes(reponse.body());
    }

    private List<List<Object>> lignes(String corps) {
        JsonNode valeurs;
        try {
            valeurs = json.readTree(corps).path("values");
        } catch (RuntimeException e) {
            throw new ServiceExterneException("Réponse de Google Sheets illisible.");
        }
        List<List<Object>> lignes = new ArrayList<>();
        for (JsonNode ligne : valeurs) {
            List<Object> cellules = new ArrayList<>(ligne.size());
            for (JsonNode cellule : ligne) {
                cellules.add(cellule(cellule));
            }
            lignes.add(cellules);
        }
        return lignes;
    }

    private static Object cellule(JsonNode noeud) {
        if (noeud.isNumber()) {
            return noeud.decimalValue();
        }
        if (noeud.isBoolean()) {
            return noeud.booleanValue();
        }
        if (noeud.isString()) {
            return noeud.stringValue();
        }
        return null;
    }

    // ---- authentification (JWT bearer, RFC 7523) ----

    private synchronized String jetonAcces() {
        Instant maintenant = horloge.instant();
        if (jeton != null && maintenant.isBefore(jeton.expireA().minusSeconds(60))) {
            return jeton.valeur();
        }
        Compte compte = chargerCompte();
        String assertion = signer(compte, maintenant);
        String formulaire = "grant_type=" + encoder("urn:ietf:params:oauth:grant-type:jwt-bearer") + "&assertion="
                + encoder(assertion);
        HttpResponse<String> reponse = envoyer(HttpRequest.newBuilder(compte.tokenUri()).timeout(DELAI)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulaire)).build(), "l'authentification Google");
        if (reponse.statusCode() != 200) {
            throw new ServiceExterneException(messageHttp("L'authentification Google", reponse));
        }
        try {
            JsonNode corps = json.readTree(reponse.body());
            String valeur = corps.path("access_token").asString("");
            if (valeur.isEmpty()) {
                throw new ServiceExterneException("L'authentification Google n'a pas renvoyé de jeton.");
            }
            jeton = new Jeton(valeur, maintenant.plusSeconds(corps.path("expires_in").asLong(3600)));
            return valeur;
        } catch (ServiceExterneException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ServiceExterneException("Réponse d'authentification Google illisible.");
        }
    }

    private Compte chargerCompte() {
        try {
            JsonNode racine = json.readTree(Files.readString(Path.of(proprietes.credentialsFile())));
            String email = racine.path("client_email").asString("");
            String pem = racine.path("private_key").asString("");
            String tokenUri = racine.path("token_uri").asString(TOKEN_URI_PAR_DEFAUT);
            if (email.isEmpty() || pem.isEmpty()) {
                throw new IllegalStateException();
            }
            byte[] der = Base64.getMimeDecoder().decode(pem.replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", ""));
            PrivateKey cle = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            return new Compte(email, cle, URI.create(tokenUri));
        } catch (IOException | RuntimeException | GeneralSecurityException e) {
            // Jamais de cause ni de message d'origine : ils pourraient citer un extrait de la clé.
            LOG.warn("Fichier de compte de service invalide ({})", e.getClass().getSimpleName());
            throw new ServiceExterneException("Le fichier du compte de service est invalide : il doit être le JSON "
                    + "téléchargé depuis Google Cloud (client_email et private_key).");
        }
    }

    private String signer(Compte compte, Instant maintenant) {
        String entete = base64Url("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String revendications = base64Url(json.writeValueAsBytes(java.util.Map.of(
                "iss", compte.email(),
                "scope", PORTEE,
                "aud", compte.tokenUri().toString(),
                "iat", maintenant.getEpochSecond(),
                "exp", maintenant.plusSeconds(3600).getEpochSecond())));
        String aSigner = entete + "." + revendications;
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(compte.cle());
            signature.update(aSigner.getBytes(StandardCharsets.US_ASCII));
            return aSigner + "." + base64Url(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new ServiceExterneException("Signature du jeton Google impossible : clé du compte de service "
                    + "invalide.");
        }
    }

    // ---- HTTP ----

    private HttpResponse<String> envoyer(HttpRequest requete, String cible) {
        try {
            return http.send(requete, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ServiceExterneException("Impossible de joindre " + cible + " (" + e.getClass().getSimpleName()
                    + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceExterneException("Appel à " + cible + " interrompu.");
        }
    }

    /** « Google Sheets a répondu 403 : The caller does not have permission » (message de Google, sans secret). */
    private String messageHttp(String cible, HttpResponse<String> reponse) {
        String detail = "";
        try {
            JsonNode corps = json.readTree(reponse.body());
            JsonNode erreur = corps.path("error");
            detail = erreur.isString()
                    ? erreur.asString("") + " " + corps.path("error_description").asString("")
                    : erreur.path("message").asString("");
        } catch (RuntimeException e) {
            // corps non JSON : on ne cite rien
        }
        String indice = switch (reponse.statusCode()) {
            case 403 -> " Vérifie que le Sheets est partagé en Lecteur avec l'adresse e-mail du compte de service.";
            case 404 -> " Vérifie JOURNAL_SHEET_ID.";
            case 400 -> " Vérifie JOURNAL_SHEET_TAB (nom exact de l'onglet).";
            default -> "";
        };
        return cible + " a répondu " + reponse.statusCode() + (detail.isBlank() ? "." : " : " + detail.strip() + ".")
                + indice;
    }

    private static String encoder(String valeur) {
        return URLEncoder.encode(valeur, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String base64Url(byte[] octets) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    private record Compte(String email, PrivateKey cle, URI tokenUri) {
    }

    private record Jeton(String valeur, Instant expireA) {
    }
}
