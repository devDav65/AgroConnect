package tg.agriconnect.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Unité de mesure, identifiée par son code (utilisé par les annonces : {@code unit_code}). Le
 * facteur vers le kg est fixé à la création et ne change plus : les quantités normalisées déjà
 * enregistrées en dépendent. Une unité sans conversion fiable n'a pas de facteur.
 */
@Entity
@Table(name = "units")
@EntityListeners(AuditingEntityListener.class)
public class Unit implements Persistable<String> {

    public static final int KG_FACTOR_SCALE = 3;

    @Id
    @Column(name = "code", length = CatalogCodes.UNIT_MAX_LENGTH, updatable = false)
    private String code;

    @Embedded
    private Names names;

    @Column(name = "kg_factor", precision = 14, scale = KG_FACTOR_SCALE, updatable = false)
    private BigDecimal kgFactor;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Unit() {}

    public Unit(String code, Names names, BigDecimal kgFactor, int sortOrder) {
        this.code = CatalogCodes.require(code, CatalogCodes.UNIT_MAX_LENGTH);
        this.names = Objects.requireNonNull(names, "names");
        if (kgFactor != null && kgFactor.signum() <= 0) {
            throw new IllegalArgumentException("Facteur strictement positif");
        }
        this.kgFactor = kgFactor;
        this.sortOrder = sortOrder;
        this.active = true;
    }

    public void rename(Names names, int sortOrder) {
        this.names = Objects.requireNonNull(names, "names");
        this.sortOrder = sortOrder;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public String getId() {
        return code;
    }

    @Override
    public boolean isNew() {
        return version == null;
    }

    public String getCode() {
        return code;
    }

    public Names getNames() {
        return names;
    }

    public BigDecimal getKgFactor() {
        return kgFactor;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
