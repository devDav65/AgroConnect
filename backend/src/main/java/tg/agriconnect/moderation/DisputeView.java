package tg.agriconnect.moderation;

import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.moderation.domain.DisputeStatus;

/**
 * Litige sur une commande (ADR 0012), vu par une partie ou par le support.
 *
 * @param mine le lecteur a ouvert le litige (toujours faux pour le support)
 */
public record DisputeView(
        UUID id,
        UUID orderId,
        Person openedBy,
        Person against,
        String description,
        DisputeStatus status,
        String conclusion,
        Instant createdAt,
        Instant closedAt,
        boolean mine) {

    public record Person(UUID id, String displayName) {}
}
