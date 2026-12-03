package tg.agriconnect.marketplace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.common.domain.UuidV7;

/** Ligne de l'historique des statuts d'une demande d'achat. */
@Entity
@Table(name = "purchase_request_status_history")
public class PurchaseRequestStatusChange {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "purchase_request_id", nullable = false, updatable = false)
    private UUID purchaseRequestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 16, updatable = false)
    private PurchaseRequestStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 16, updatable = false)
    private PurchaseRequestStatus toStatus;

    /** Absent pour un changement automatique (expiration). */
    @Column(name = "changed_by", updatable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected PurchaseRequestStatusChange() {}

    public PurchaseRequestStatusChange(
            UUID purchaseRequestId,
            PurchaseRequestStatus fromStatus,
            PurchaseRequestStatus toStatus,
            UUID changedBy,
            Instant changedAt) {
        this.id = UuidV7.randomUuid();
        this.purchaseRequestId = purchaseRequestId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public PurchaseRequestStatus getFromStatus() {
        return fromStatus;
    }

    public PurchaseRequestStatus getToStatus() {
        return toStatus;
    }

    public UUID getChangedBy() {
        return changedBy;
    }
}
