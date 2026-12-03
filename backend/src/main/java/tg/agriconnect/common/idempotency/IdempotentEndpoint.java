package tg.agriconnect.common.idempotency;

import java.util.List;

/**
 * Endpoint {@code POST} qui accepte l'en-tête {@code Idempotency-Key}, déclaré par le module qui le
 * possède (bean Spring). Indispensable à la synchronisation hors ligne : un client qui n'a pas reçu
 * la réponse renvoie la même requête avec la même clé et reçoit la réponse d'origine, sans
 * doublon.
 *
 * @param patterns chemins au format {@code PathPattern} (ex. {@code /api/v1/listings})
 */
public record IdempotentEndpoint(List<String> patterns) {

    public IdempotentEndpoint {
        patterns = List.copyOf(patterns);
        if (patterns.isEmpty()) {
            throw new IllegalArgumentException("Au moins un chemin");
        }
    }

    public static IdempotentEndpoint post(String... patterns) {
        return new IdempotentEndpoint(List.of(patterns));
    }
}
