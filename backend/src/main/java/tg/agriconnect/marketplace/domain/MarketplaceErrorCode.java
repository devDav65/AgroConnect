package tg.agriconnect.marketplace.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module marketplace. */
public enum MarketplaceErrorCode implements ErrorCode {
    LISTING_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Annonce visible mais appartenant à un autre utilisateur. */
    LISTING_NOT_OWNED(HttpStatus.FORBIDDEN),
    /** Identifiant fourni par le client déjà utilisé. */
    LISTING_ALREADY_EXISTS(HttpStatus.CONFLICT),
    /** Changement de statut impossible depuis le statut actuel. */
    LISTING_STATUS_CONFLICT(HttpStatus.CONFLICT),
    /** Reprise d'une annonce dont la disponibilité est dépassée : la prolonger d'abord. */
    LISTING_EXPIRED(HttpStatus.CONFLICT),
    /** Produit inconnu, inactif ou de catégorie inactive. */
    LISTING_PRODUCT_INVALID(HttpStatus.BAD_REQUEST),
    LISTING_UNIT_INVALID(HttpStatus.BAD_REQUEST),
    LISTING_REGION_INVALID(HttpStatus.BAD_REQUEST),
    /** Dates de disponibilité incohérentes (fin passée, fin avant début, plus d'un an). */
    LISTING_AVAILABILITY_INVALID(HttpStatus.BAD_REQUEST),
    /** Photo en double dans la liste. */
    LISTING_PHOTOS_INVALID(HttpStatus.BAD_REQUEST),
    /** Photo déjà attachée à une autre annonce. */
    LISTING_PHOTO_IN_USE(HttpStatus.CONFLICT);

    private final HttpStatus status;

    MarketplaceErrorCode(HttpStatus status) {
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
