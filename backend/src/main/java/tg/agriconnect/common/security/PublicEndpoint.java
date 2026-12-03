package tg.agriconnect.common.security;

import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpMethod;

/**
 * Endpoint accessible sans authentification, déclaré par le module qui le possède (bean Spring).
 * Tout le reste exige une authentification (refus par défaut, {@code SecurityConfig}).
 *
 * <p>Un jeton présent mais invalide reste refusé (401), même sur un endpoint public.
 */
public record PublicEndpoint(HttpMethod method, List<String> patterns) {

    public PublicEndpoint {
        Objects.requireNonNull(method, "method");
        patterns = List.copyOf(patterns);
        if (patterns.isEmpty()) {
            throw new IllegalArgumentException("Au moins un chemin");
        }
    }

    public static PublicEndpoint get(String... patterns) {
        return new PublicEndpoint(HttpMethod.GET, List.of(patterns));
    }

    public static PublicEndpoint post(String... patterns) {
        return new PublicEndpoint(HttpMethod.POST, List.of(patterns));
    }
}
