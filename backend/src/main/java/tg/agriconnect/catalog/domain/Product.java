package tg.agriconnect.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/**
 * Produit agricole d'une catégorie. Un produit actif appartient toujours à une catégorie active ;
 * désactivé plutôt que supprimé (les annonces y feront référence).
 */
@Entity
@Table(name = "products")
public class Product extends BaseEntity {

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(name = "code", nullable = false, updatable = false, length = CatalogCodes.MAX_LENGTH)
    private String code;

    @Embedded
    private Names names;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected Product() {}

    /** Nouveau produit, actif : sa catégorie doit l'être aussi. */
    public Product(Category category, String code, Names names, int sortOrder) {
        requireActive(category);
        this.categoryId = category.getId();
        this.code = CatalogCodes.require(code, CatalogCodes.MAX_LENGTH);
        this.names = Objects.requireNonNull(names, "names");
        this.sortOrder = sortOrder;
        this.active = true;
    }

    public void update(Category category, Names names, int sortOrder) {
        if (active) {
            requireActive(category);
        }
        this.categoryId = category.getId();
        this.names = Objects.requireNonNull(names, "names");
        this.sortOrder = sortOrder;
    }

    public void activate(Category category) {
        if (!category.getId().equals(categoryId)) {
            throw new IllegalArgumentException("Catégorie du produit attendue");
        }
        requireActive(category);
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    private static void requireActive(Category category) {
        if (!category.isActive()) {
            throw new BusinessException(CatalogErrorCode.CATEGORY_INACTIVE, "La catégorie est désactivée");
        }
    }

    public UUID getCategoryId() {
        return categoryId;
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
