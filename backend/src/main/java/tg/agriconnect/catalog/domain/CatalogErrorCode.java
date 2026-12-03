package tg.agriconnect.catalog.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module catalog. */
public enum CatalogErrorCode implements ErrorCode {
    CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND),
    UNIT_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Code déjà utilisé par un autre élément du même référentiel. */
    CATALOG_CODE_TAKEN(HttpStatus.CONFLICT),
    /** Produit actif dans une catégorie désactivée. */
    CATEGORY_INACTIVE(HttpStatus.CONFLICT);

    private final HttpStatus status;

    CatalogErrorCode(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
