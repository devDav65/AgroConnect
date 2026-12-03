package tg.agriconnect.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import tg.agriconnect.common.domain.BaseEntity;

/** Catégorie de produits (céréales, fruits…). Désactivée plutôt que supprimée. */
@Entity
@Table(name = "categories")
public class Category extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = CatalogCodes.MAX_LENGTH)
    private String code;

    @Embedded
    private Names names;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected Category() {}

    public Category(String code, Names names, int sortOrder) {
        this.code = CatalogCodes.require(code, CatalogCodes.MAX_LENGTH);
        this.names = Objects.requireNonNull(names, "names");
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

    public String getCode() {
        return code;
    }

    public Names getNames() {
        return names;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }
}
