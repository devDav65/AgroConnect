package tg.agriconnect.storage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/**
 * Photo envoyée par un utilisateur. Les clés des objets S3 sont dérivées de l'identifiant : le
 * client ne choisit jamais un nom de fichier.
 */
@Entity
@Table(name = "media")
public class Media extends BaseEntity {

    public static final long MAX_SIZE_BYTES = 8L * 1024 * 1024;
    public static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png");

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private MediaStatus status;

    @Column(name = "declared_content_type", nullable = false, updatable = false, length = 32)
    private String declaredContentType;

    @Column(name = "declared_size_bytes", nullable = false, updatable = false)
    private long declaredSizeBytes;

    @Column(name = "width")
    private Integer width;

    @Column(name = "height")
    private Integer height;

    @Column(name = "display_size_bytes")
    private Long displaySizeBytes;

    @Column(name = "thumbnail_size_bytes")
    private Long thumbnailSizeBytes;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected Media() {}

    public Media(UUID ownerId, String contentType, long sizeBytes) {
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw new BusinessException(StorageErrorCode.MEDIA_TYPE_NOT_ALLOWED, "JPEG ou PNG uniquement");
        }
        if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
            throw new BusinessException(StorageErrorCode.MEDIA_TOO_LARGE, "8 Mo au plus");
        }
        this.declaredContentType = contentType;
        this.declaredSizeBytes = sizeBytes;
        this.status = MediaStatus.PENDING;
    }

    public void markReady(int width, int height, long displaySize, long thumbnailSize, Instant now) {
        this.width = width;
        this.height = height;
        this.displaySizeBytes = displaySize;
        this.thumbnailSizeBytes = thumbnailSize;
        this.confirmedAt = now;
        this.status = MediaStatus.READY;
    }

    /** Objet envoyé par le client, supprimé après traitement. */
    public String uploadKey() {
        return "uploads/" + getId();
    }

    public String displayKey() {
        return "media/" + getId() + "/display.jpg";
    }

    public String thumbnailKey() {
        return "media/" + getId() + "/thumbnail.jpg";
    }

    public boolean isReady() {
        return status == MediaStatus.READY;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public MediaStatus getStatus() {
        return status;
    }

    public String getDeclaredContentType() {
        return declaredContentType;
    }

    public long getDeclaredSizeBytes() {
        return declaredSizeBytes;
    }

    public Integer getWidth() {
        return width;
    }

    public Integer getHeight() {
        return height;
    }
}
