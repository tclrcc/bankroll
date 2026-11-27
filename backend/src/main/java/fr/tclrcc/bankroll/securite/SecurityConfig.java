package fr.tclrcc.bankroll.securite;

import java.time.Clock;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.server.servlet.CookieSameSiteSupplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices.RememberMeTokenAlgorithm;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Sécurité (SPEC §9) : un seul utilisateur, connexion par formulaire (réponses JSON pour Angular),
 * remember-me 30 jours, CSRF par cookie {@code XSRF-TOKEN}, limitation des échecs de connexion.
 * Tout {@code /api/**} est protégé sauf {@code /api/health} et la connexion ; le reste (shell Angular,
 * fichiers statiques) est public car il ne contient aucune donnée.
 */
@Configuration
public class SecurityConfig {

    static final String LOGIN_URL = "/api/auth/login";
    static final String LOGOUT_URL = "/api/auth/logout";
    static final String REMEMBER_ME_COOKIE = "remember-me";

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(AppSecurityProperties properties) {
        return new InMemoryUserDetailsManager(User.withUsername(properties.user())
                .password(properties.passwordHash())
                .roles("USER")
                .build());
    }

    @Bean
    LoginAttemptLimiter loginAttemptLimiter(AppSecurityProperties properties) {
        return new LoginAttemptLimiter(properties.loginMaxFailures(), properties.loginFailureWindow(),
                Clock.systemUTC());
    }

    @Bean
    TokenBasedRememberMeServices rememberMeServices(AppSecurityProperties properties,
                                                    UserDetailsService userDetailsService) {
        var services = new TokenBasedRememberMeServices(properties.rememberMeKey(), userDetailsService,
                RememberMeTokenAlgorithm.SHA256);
        services.setMatchingAlgorithm(RememberMeTokenAlgorithm.SHA256);
        services.setCookieName(REMEMBER_ME_COOKIE);
        services.setParameter("remember-me");
        services.setTokenValiditySeconds(Math.toIntExact(properties.rememberMeValidity().toSeconds()));
        services.setUseSecureCookie(properties.cookieSecure());
        return services;
    }

    /** SameSite=Lax sur tous les cookies émis par Tomcat (session, remember-me, XSRF-TOKEN). */
    @Bean
    CookieSameSiteSupplier sameSiteLax() {
        return CookieSameSiteSupplier.ofLax();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AppSecurityProperties properties,
                                            TokenBasedRememberMeServices rememberMeServices,
                                            LoginAttemptLimiter limiter,
                                            SecurityJsonResponses responses) {
        RequestMatcher loginRequest = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, LOGIN_URL);
        AuthenticationEntryPoint entryPoint = (request, response, ex) ->
                responses.problem(request, response, HttpStatus.UNAUTHORIZED, "Authentification requise.");

        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(loginRequest).permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .csrf(csrf -> csrf.spa())
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                .addFilterBefore(new LoginRateLimitFilter(loginRequest, limiter, responses),
                        UsernamePasswordAuthenticationFilter.class)
                .formLogin(form -> form
                        .loginPage("/connexion")
                        .loginProcessingUrl(LOGIN_URL)
                        .successHandler(loginSuccess(limiter, responses))
                        .failureHandler(loginFailure(limiter, responses)))
                .rememberMe(remember -> remember
                        .rememberMeServices(rememberMeServices)
                        .key(properties.rememberMeKey()))
                .logout(logout -> logout
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, LOGOUT_URL))
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
                        .deleteCookies("JSESSIONID", REMEMBER_ME_COOKIE))
                .requestCache(cache -> cache.disable())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDenied(entryPoint, loginRequest, responses)));
        return http.build();
    }

    private static AuthenticationSuccessHandler loginSuccess(LoginAttemptLimiter limiter,
                                                             SecurityJsonResponses responses) {
        return (request, response, authentication) -> {
            limiter.reset(request.getRemoteAddr());
            // Le jeton CSRF est renouvelé à la connexion : on émet tout de suite le nouveau cookie.
            CsrfCookieFilter.loadToken(request);
            responses.json(response, HttpStatus.OK, new CurrentUser(authentication.getName()));
        };
    }

    private static AuthenticationFailureHandler loginFailure(LoginAttemptLimiter limiter,
                                                             SecurityJsonResponses responses) {
        return (request, response, exception) -> {
            limiter.recordFailure(request.getRemoteAddr());
            log.warn("Échec de connexion depuis {}", request.getRemoteAddr());
            responses.problem(request, response, HttpStatus.UNAUTHORIZED, "Identifiant ou mot de passe incorrect.");
        };
    }

    /**
     * Jeton CSRF absent ou invalide : 401 si l'appelant n'est pas authentifié (« sans session = 401 »),
     * sinon 403. La connexion elle-même renvoie 403 pour signaler clairement le problème de jeton.
     */
    private static AccessDeniedHandler accessDenied(AuthenticationEntryPoint entryPoint, RequestMatcher loginRequest,
                                                    SecurityJsonResponses responses) {
        return (request, response, ex) -> {
            if (ex instanceof CsrfException && !isLoginRequest(request, loginRequest) && !isAuthenticated()) {
                entryPoint.commence(request, response, null);
                return;
            }
            String detail = ex instanceof CsrfException ? "Jeton CSRF absent ou invalide." : "Accès refusé.";
            responses.problem(request, response, HttpStatus.FORBIDDEN, detail);
        };
    }

    private static boolean isLoginRequest(HttpServletRequest request, RequestMatcher loginRequest) {
        return loginRequest.matches(request);
    }

    private static boolean isAuthenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
