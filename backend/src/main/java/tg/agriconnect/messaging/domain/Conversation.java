package tg.agriconnect.messaging.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;

/**
 * Conversation entre l'acheteur d'une demande d'achat et un vendeur (ADR 0011). Une seule par
 * paire (demande, vendeur). {@code lastMessageAt} est mis à jour par une requête dédiée, sans
 * verrou optimiste.
 */
@Entity
@Table(name = "conversations")
public class Conversation extends BaseEntity {

    @Column(name = "purchase_request_id", nullable = false, updatable = false)
    private UUID purchaseRequestId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "last_message_at", insertable = false, updatable = false)
    private Instant lastMessageAt;

    protected Conversation() {}

    public Conversation(UUID purchaseRequestId, UUID buyerId, UUID sellerId, UUID productId) {
        super(UuidV7.randomUuid());
        if (buyerId.equals(sellerId)) {
            throw new IllegalArgumentException("Acheteur et vendeur identiques");
        }
        this.purchaseRequestId = purchaseRequestId;
        this.buyerId = buyerId;
        this.sellerId = sellerId;
        this.productId = productId;
    }

    public boolean isParticipant(UUID userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    public UUID otherParty(UUID userId) {
        return buyerId.equals(userId) ? sellerId : buyerId;
    }

    public UUID getPurchaseRequestId() {
        return purchaseRequestId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getProductId() {
        return productId;
    }

    public Instant getLastMessageAt() {
        return lastMessageAt;
    }
}
