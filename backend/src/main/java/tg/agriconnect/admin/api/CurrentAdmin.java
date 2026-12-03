package tg.agriconnect.admin.api;

import java.util.UUID;
import tg.agriconnect.common.security.CurrentActor;

/** Identifiant de l'admin authentifié (les endpoints admin exigent toujours un jeton). */
final class CurrentAdmin {

    private CurrentAdmin() {}

    static UUID id() {
        return CurrentActor.id().orElseThrow(() -> new IllegalStateException("Admin non authentifié"));
    }
}
