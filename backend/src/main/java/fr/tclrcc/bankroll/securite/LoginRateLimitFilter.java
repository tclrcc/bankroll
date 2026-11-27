package fr.tclrcc.bankroll.securite;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/** Refuse (429) les tentatives de connexion d'une IP qui a dépassé le nombre d'échecs autorisé. */
class LoginRateLimitFilter extends OncePerRequestFilter {

    private final RequestMatcher loginRequest;
    private final LoginAttemptLimiter limiter;
    private final SecurityJsonResponses responses;

    LoginRateLimitFilter(RequestMatcher loginRequest, LoginAttemptLimiter limiter, SecurityJsonResponses responses) {
        this.loginRequest = loginRequest;
        this.limiter = limiter;
        this.responses = responses;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (loginRequest.matches(request)) {
            Optional<Duration> blocked = limiter.blockedFor(request.getRemoteAddr());
            if (blocked.isPresent()) {
                long seconds = Math.max(1, blocked.get().toSeconds());
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
                responses.problem(request, response, HttpStatus.TOO_MANY_REQUESTS,
                        "Trop de tentatives de connexion. Réessayez dans " + Math.ceilDiv(seconds, 60) + " min.");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
