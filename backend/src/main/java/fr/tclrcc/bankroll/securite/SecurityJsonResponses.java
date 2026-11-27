package fr.tclrcc.bankroll.securite;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Écrit les réponses JSON des filtres de sécurité (hors MVC) : corps ProblemDetail (RFC 9457)
 * pour les erreurs, JSON simple pour les succès. N'écrase jamais les en-têtes déjà posés
 * (notamment le {@code Set-Cookie: XSRF-TOKEN}).
 */
@Component
public class SecurityJsonResponses {

    private final JsonMapper jsonMapper;

    public SecurityJsonResponses(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public void problem(HttpServletRequest request, HttpServletResponse response,
                        HttpStatus status, String detail) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", status.getReasonPhrase());
        body.put("status", status.value());
        body.put("detail", detail);
        body.put("instance", request.getRequestURI());
        write(response, status, MediaType.APPLICATION_PROBLEM_JSON_VALUE, body);
    }

    public void json(HttpServletResponse response, HttpStatus status, Object body) throws IOException {
        write(response, status, MediaType.APPLICATION_JSON_VALUE, body);
    }

    private void write(HttpServletResponse response, HttpStatus status, String contentType, Object body)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(contentType);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getOutputStream(), body);
    }
}
