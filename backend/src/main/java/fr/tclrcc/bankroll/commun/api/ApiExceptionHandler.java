package fr.tclrcc.bankroll.commun.api;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Toutes les erreurs de l'API sortent en {@code ProblemDetail} (RFC 9457). */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ConflitMetierException.class)
    ProblemDetail conflit(ConflitMetierException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setType(URI.create(ex.type()));
        problem.setTitle(ex.titre());
        ex.proprietes().forEach(problem::setProperty);
        return problem;
    }

    @ExceptionHandler(ServiceExterneException.class)
    ProblemDetail serviceExterne(ServiceExterneException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, ex.getMessage());
        problem.setType(URI.create("service-externe"));
        problem.setTitle("Service externe indisponible");
        return problem;
    }

    @ExceptionHandler(ErreurApiException.class)
    ProblemDetail erreurApi(ErreurApiException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.statut(), ex.getMessage());
        problem.setType(URI.create(ex.type()));
        problem.setTitle(ex.titre());
        return problem;
    }

    @ExceptionHandler(RessourceIntrouvableException.class)
    ProblemDetail introuvable(RessourceIntrouvableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Ressource introuvable");
        return problem;
    }

    @ExceptionHandler({RequeteInvalideException.class, IllegalArgumentException.class})
    ProblemDetail requeteInvalide(RuntimeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Requête invalide");
        return problem;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        for (FieldError erreur : ex.getBindingResult().getFieldErrors()) {
            erreurs.putIfAbsent(erreur.getField(), erreur.getDefaultMessage());
        }
        ProblemDetail problem = ex.getBody();
        problem.setTitle("Validation échouée");
        problem.setDetail("Certains champs sont invalides.");
        problem.setProperty("erreurs", erreurs);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }
}
