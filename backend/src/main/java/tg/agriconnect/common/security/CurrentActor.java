package tg.agriconnect.common.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Identifiant de l'utilisateur authentifié de la requête courante. Le nom de l'authentification
 * est l'identifiant (UUID) de l'utilisateur : c'est le {@code sub} du JWT (lot 2, ADR 0003).
 */
public final class CurrentActor {

    /** Claim du JWT qui porte l'identifiant de la session (ADR 0003). */
    public static final String SESSION_CLAIM = "sid";

    private CurrentActor() {}

    /** Vide si la requête n'est pas authentifiée (ou si le nom n'est pas un UUID). */
    public static Optional<UUID> id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(authentication.getName()));
        } catch (IllegalArgumentException notAUuid) {
            return Optional.empty();
        }
    }
}
