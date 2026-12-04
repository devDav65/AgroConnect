package tg.agriconnect.storage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/**
 * Document privé (photo d'une pièce d'identité, ADR 0012), dans le bucket séparé. Réencodé sans
 * métadonnées à la confirmation, supprimé (objet) à la purge ; la ligne reste comme trace.
 */
@Entity
@Table(name = "private_documents")
public class PrivateDocument extends BaseEntity {

    public enum Status {
        PENDING,
        READY,
        PURGED
    }

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    @Column(name = "declared_content_type", nullable = false, updatable = false, length = 32)
    private String declaredContentType;

    @Column(name = "declared_size_bytes", nullable = false, updatable = false)
    private long declaredSizeBytes;

    @Column(name = "width")
    private Integer width;

    @Column(name = "height")
    private Integer height;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "purged_at")
    private Instant purgedAt;

    protected PrivateDocument() {}

    public PrivateDocument(UUID ownerId, String contentType, long sizeBytes) {
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        if (!Media.ALLOWED_TYPES.contains(contentType)) {
            throw new BusinessException(StorageErrorCode.MEDIA_TYPE_NOT_ALLOWED, "JPEG ou PNG uniquement");
        }
        if (sizeBytes <= 0 || sizeBytes > Media.MAX_SIZE_BYTES) {
            throw new BusinessException(StorageErrorCode.MEDIA_TOO_LARGE, "8 Mo au plus");
        }
        this.declaredContentType = contentType;
        this.declaredSizeBytes = sizeBytes;
        this.status = Status.PENDING;
    }

    public void markReady(int width, int height, Instant now) {
        this.width = width;
        this.height = height;
        this.confirmedAt = now;
        this.status = Status.READY;
    }

    public void markPurged(Instant now) {
        this.status = Status.PURGED;
        this.purgedAt = now;
    }

    public String uploadKey() {
        return "identity-uploads/" + getId();
    }

    public String documentKey() {
        return "identity/" + getId() + ".jpg";
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public Status getStatus() {
        return status;
    }

    public String getDeclaredContentType() {
        return declaredContentType;
    }

    public long getDeclaredSizeBytes() {
        return declaredSizeBytes;
    }
}
