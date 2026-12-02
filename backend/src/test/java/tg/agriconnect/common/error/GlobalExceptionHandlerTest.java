package tg.agriconnect.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Format des erreurs (RFC 9457 + code métier), testé sans contexte Spring. */
class GlobalExceptionHandlerTest {

    enum TestErrorCode implements ErrorCode {
        LISTING_NOT_FOUND;

        @Override
        public String code() {
            return name();
        }

        @Override
        public HttpStatus status() {
            return HttpStatus.NOT_FOUND;
        }
    }

    record CreateRequest(@NotBlank String title, @Positive long priceXof) {}

    @RestController
    static class DummyController {

        @PostMapping("/items")
        ResponseEntity<Void> create(@Valid @RequestBody CreateRequest request) {
            return ResponseEntity.noContent().build();
        }

        @GetMapping("/business")
        void business() {
            throw new BusinessException(
                    TestErrorCode.LISTING_NOT_FOUND, "Listing not found", Map.of("listingId", "42"));
        }

        @GetMapping("/throttled")
        void throttled() {
            throw new BusinessException(
                    CommonErrorCode.TOO_MANY_REQUESTS, "Too many", Map.of(ProblemDetails.RETRY_AFTER_SECONDS, 42L));
        }

        @GetMapping("/denied")
        void denied() {
            throw new AccessDeniedException("nope");
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secret internal detail");
        }
    }

    private final MockMvcTester mvc = MockMvcTester.create(MockMvcBuilders.standaloneSetup(new DummyController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build());

    @Test
    void validationErrorsAreReportedFieldByField() {
        assertThat(mvc.post()
                        .uri("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"priceXof\":-5}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .satisfies(json -> {
                    assertThat(json).extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
                    assertThat(json)
                            .extractingPath("$.errors[*].field")
                            .asArray()
                            .containsExactlyInAnyOrder("title", "priceXof");
                });
    }

    @Test
    void malformedJsonGetsGenericCode() {
        assertThat(mvc.post()
                        .uri("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{oops"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("MALFORMED_REQUEST");
    }

    @Test
    void businessExceptionUsesItsCodeStatusAndProperties() {
        assertThat(mvc.get().uri("/business"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .satisfies(json -> {
                    assertThat(json).extractingPath("$.code").isEqualTo("LISTING_NOT_FOUND");
                    assertThat(json).extractingPath("$.listingId").isEqualTo("42");
                });
    }

    @Test
    void accessDeniedIsForbiddenNotInternalError() {
        assertThat(mvc.get().uri("/denied"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("ACCESS_DENIED");
    }

    @Test
    void unexpectedErrorDoesNotLeakDetails() {
        assertThat(mvc.get().uri("/boom"))
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyText()
                .contains("INTERNAL_ERROR")
                .doesNotContain("secret internal detail");
    }

    @Test
    void unsupportedMethodGetsGenericCode() {
        assertThat(mvc.delete().uri("/items"))
                .hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("METHOD_NOT_ALLOWED");
    }

    @Test
    void problemDetailsFactorySetsCode() {
        ProblemDetail problem = ProblemDetails.of(CommonErrorCode.NOT_FOUND, "x");
        assertThat(problem.getStatus()).isEqualTo(404);
        assertThat(problem.getProperties()).containsEntry("code", "NOT_FOUND");
    }

    @Test
    void retryAfterIsExposedAsHeaderAndProperty() {
        assertThat(mvc.get().uri("/throttled"))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader("Retry-After", "42")
                .bodyJson()
                .satisfies(json -> {
                    assertThat(json).extractingPath("$.code").isEqualTo("TOO_MANY_REQUESTS");
                    assertThat(json).extractingPath("$.retryAfterSeconds").isEqualTo(42);
                });
    }
}
