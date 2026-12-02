package tg.agriconnect.common.error;

import java.util.List;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Fabrique des {@link ProblemDetail} conformes aux conventions d'API (docs/api-conventions.md). */
public final class ProblemDetails {

    public static final String CODE = "code";
    public static final String ERRORS = "errors";

    /** Délai d'attente en secondes (rate limiting, renvoi d'OTP), recopié dans {@code Retry-After}. */
    public static final String RETRY_AFTER_SECONDS = "retryAfterSeconds";

    private ProblemDetails() {}

    public static ProblemDetail of(ErrorCode errorCode, String detail) {
        return of(errorCode.status(), errorCode, detail);
    }

    public static ProblemDetail of(HttpStatusCode status, ErrorCode errorCode, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(CODE, errorCode.code());
        return problem;
    }

    /** Erreur de validation d'un champ : {@code field} au format chemin JSON (ex. {@code items[0].quantity}). */
    public record FieldError(String field, String code, String message) {}

    public static ProblemDetail validation(List<FieldError> errors) {
        ProblemDetail problem = of(CommonErrorCode.VALIDATION_FAILED, "La requête contient des champs invalides.");
        problem.setProperty(ERRORS, errors);
        return problem;
    }
}
