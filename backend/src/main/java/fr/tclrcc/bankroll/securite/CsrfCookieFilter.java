package fr.tclrcc.bankroll.securite;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Les jetons CSRF sont différés : sans cet accès explicite, le cookie {@code XSRF-TOKEN}
 * ne serait émis que lorsqu'un formulaire serveur le demande, ce qui n'arrive jamais avec Angular.
 * Placé juste après le {@code CsrfFilter} : le cookie est posé avant toute réponse 401/403.
 */
class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        loadToken(request);
        chain.doFilter(request, response);
    }

    static void loadToken(HttpServletRequest request) {
        if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            token.getToken();
        }
    }
}
