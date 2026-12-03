package tg.agriconnect.identity.api;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import tg.agriconnect.identity.application.TokenService;

/** Utilisateur et session de la requête, lus dans l'access token vérifié (jamais dans le corps). */
record CurrentSession(UUID userId, UUID sessionId) {

    static CurrentSession of(Jwt jwt) {
        return new CurrentSession(
                UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString(TokenService.SESSION_CLAIM)));
    }
}
