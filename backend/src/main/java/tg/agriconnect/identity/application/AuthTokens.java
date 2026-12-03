package tg.agriconnect.identity.application;

import java.time.Instant;
import java.util.UUID;

/** Jetons délivrés à l'inscription, à la connexion ou au rafraîchissement. */
public record AuthTokens(
        UUID userId,
        UUID sessionId,
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        Instant refreshTokenExpiresAt) {

    /** Jamais de jeton dans les logs. */
    @Override
    public String toString() {
        return "AuthTokens[userId=" + userId + ", sessionId=" + sessionId + "]";
    }
}
