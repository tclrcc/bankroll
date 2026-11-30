package fr.tclrcc.bankroll.capture;

import org.springframework.http.HttpStatus;

import fr.tclrcc.bankroll.commun.api.ErreurApiException;

/** Le moteur de lecture ne répond pas (absent, occupé, trop long) : 503 {@code ProblemDetail}. */
public class LectureIndisponibleException extends ErreurApiException {

    public LectureIndisponibleException(String message) {
        this(message, null);
    }

    public LectureIndisponibleException(String message, Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "lecture-indisponible", "Lecture indisponible", message, cause);
    }
}
