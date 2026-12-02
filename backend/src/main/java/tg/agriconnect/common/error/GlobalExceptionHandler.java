package tg.agriconnect.common.error;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Convertit toutes les erreurs en Problem Details (RFC 9457) avec un champ {@code code} métier
 * stable et, pour la validation, une liste {@code errors} champ par champ. Aucun détail interne
 * (trace, message d'exception technique) n'est exposé.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex) {
        ProblemDetail problem = ProblemDetails.of(ex.getErrorCode(), ex.getMessage());
        ex.getProperties().forEach(problem::setProperty);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(problem.getStatus());
        // Délai d'attente (ex. rate limiting, renvoi d'OTP) : aussi en en-tête standard Retry-After.
        if (ex.getProperties().get(ProblemDetails.RETRY_AFTER_SECONDS) instanceof Number seconds) {
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds.longValue()));
        }
        return response.body(problem);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
        List<ProblemDetails.FieldError> errors = ex.getConstraintViolations().stream()
                .map(v -> new ProblemDetails.FieldError(
                        v.getPropertyPath().toString(),
                        v.getConstraintDescriptor()
                                .getAnnotation()
                                .annotationType()
                                .getSimpleName(),
                        v.getMessage()))
                .toList();
        return badRequest(ProblemDetails.validation(errors));
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        ProblemDetail problem = ProblemDetails.of(
                CommonErrorCode.CONFLICT, "La ressource a été modifiée entre-temps. Rechargez-la puis réessayez.");
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    /** Refus levé par la sécurité de méthode (@PreAuthorize) : ne doit pas devenir une erreur 500. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail problem = ProblemDetails.of(CommonErrorCode.ACCESS_DENIED, "Accès refusé.");
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        ProblemDetail problem = ProblemDetails.of(CommonErrorCode.UNAUTHENTICATED, "Authentification requise.");
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        ProblemDetail problem = ProblemDetails.of(CommonErrorCode.INTERNAL_ERROR, "Une erreur interne est survenue.");
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ProblemDetails.FieldError> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> new ProblemDetails.FieldError(
                        error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName(),
                        error.getCode(),
                        error.getDefaultMessage()))
                .toList();
        return handleExceptionInternal(ex, ProblemDetails.validation(errors), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ProblemDetails.FieldError> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new ProblemDetails.FieldError(
                                result.getMethodParameter().getParameterName(),
                                lastCode(error),
                                error.getDefaultMessage())))
                .toList();
        return handleExceptionInternal(ex, ProblemDetails.validation(errors), headers, status, request);
    }

    /** Ajoute le code métier générique aux erreurs Spring MVC standard (404, 405, 415…). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        // Certaines exceptions Spring (405, 406…) arrivent sans corps : partir de leur ProblemDetail.
        if (body == null && ex instanceof ErrorResponse errorResponse) {
            body = errorResponse.getBody();
        }
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey(ProblemDetails.CODE))) {
            problem.setProperty(
                    ProblemDetails.CODE,
                    CommonErrorCode.fromStatus(statusCode.value()).code());
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    private static String lastCode(MessageSourceResolvable error) {
        String[] codes = error.getCodes();
        return codes == null || codes.length == 0 ? null : codes[codes.length - 1];
    }

    private static ResponseEntity<ProblemDetail> badRequest(ProblemDetail problem) {
        return ResponseEntity.badRequest().body(problem);
    }
}
