package tg.agriconnect.messaging.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Conversation vue par un participant.
 *
 * @param otherLastReadAt accusé de lecture de l'autre partie (fiche seulement)
 */
public record ConversationView(
        UUID id,
        UUID purchaseRequestId,
        String productCode,
        String categoryCode,
        Party buyer,
        Party seller,
        Role viewerRole,
        MessageView lastMessage,
        long unreadCount,
        Instant otherLastReadAt,
        Instant lastMessageAt,
        Instant createdAt) {

    public enum Role {
        BUYER,
        SELLER
    }

    /** Partie : nom affiché seulement, jamais le numéro. */
    public record Party(UUID id, String displayName, boolean verified) {}

    /** Message ; {@code body} absent s'il a été supprimé. */
    public record MessageView(
            UUID id, Role author, boolean mine, String body, boolean deleted, boolean hidden, Instant createdAt) {}
}
