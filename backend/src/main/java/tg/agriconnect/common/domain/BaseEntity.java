package tg.agriconnect.common.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.Hibernate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Classe de base des entités : identifiant UUID v7 attribué par l'application (ou fourni par un
 * client mobile pour une ressource créée hors ligne), horodatages UTC, auteur et version pour le
 * verrouillage optimiste.
 *
 * <p>Colonnes attendues dans chaque table : {@code id uuid}, {@code created_at timestamptz},
 * {@code updated_at timestamptz}, {@code created_by uuid}, {@code version bigint}.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Renseigné automatiquement dès que l'authentification existe (lot 2). */
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Nouvel identifiant UUID v7 généré côté serveur. */
    protected BaseEntity() {
        this.id = UuidV7.randomUuid();
    }

    /** Identifiant fourni (ex. UUID généré par le client mobile hors ligne). */
    protected BaseEntity(UUID id) {
        this.id = Objects.requireNonNull(id, "id");
    }

    @Override
    public UUID getId() {
        return id;
    }

    /** Nouvelle entité tant qu'elle n'a pas été persistée (la version est attribuée à l'insertion). */
    @Override
    public boolean isNew() {
        return version == null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof BaseEntity other
                && Hibernate.getClass(this) == Hibernate.getClass(other)
                && id.equals(other.id);
    }

    @Override
    public final int hashCode() {
        return id.hashCode();
    }
}
