package tg.agriconnect.marketplace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.common.domain.UuidV7;

/** Ligne de l'historique des statuts d'une annonce ({@code DELETED} pour la suppression). */
@Entity
@Table(name = "listing_status_history")
public class ListingStatusChange {

    public static final String DELETED = "DELETED";

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "from_status", length = 16, updatable = false)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, length = 16, updatable = false)
    private String toStatus;

    /** Absent pour un changement automatique (expiration). */
    @Column(name = "changed_by", updatable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected ListingStatusChange() {}

    public ListingStatusChange(UUID listingId, String fromStatus, String toStatus, UUID changedBy, Instant changedAt) {
        this.id = UuidV7.randomUuid();
        this.listingId = listingId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public static ListingStatusChange of(UUID listingId, ListingStatus from, ListingStatus to, UUID by, Instant at) {
        return new ListingStatusChange(listingId, from == null ? null : from.name(), to.name(), by, at);
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }

    public UUID getChangedBy() {
        return changedBy;
    }
}
