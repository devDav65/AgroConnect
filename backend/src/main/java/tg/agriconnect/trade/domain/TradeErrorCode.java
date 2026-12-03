package tg.agriconnect.trade.domain;

import org.springframework.http.HttpStatus;
import tg.agriconnect.common.error.ErrorCode;

/** Codes d'erreur du module trade (ADR 0010). */
public enum TradeErrorCode implements ErrorCode {
    /** Négociation inexistante ou dont l'appelant n'est pas partie. */
    NEGOTIATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Identifiant client déjà utilisé, ou négociation déjà ouverte pour cette demande et cette annonce. */
    NEGOTIATION_ALREADY_EXISTS(HttpStatus.CONFLICT),
    /**
     * Point de départ impossible : demande non acceptée, besoin fermé ou échu, annonce d'un autre ou
     * d'un autre produit, besoin de l'appelant lui-même.
     */
    NEGOTIATION_SOURCE_INVALID(HttpStatus.CONFLICT),
    /** Négociation terminée (conclue, rompue, échue). */
    NEGOTIATION_STATUS_CONFLICT(HttpStatus.CONFLICT),
    /** La dernière offre est la sienne : attendre la réponse de l'autre partie. */
    NEGOTIATION_NOT_YOUR_TURN(HttpStatus.CONFLICT),
    /** L'offre visée n'est plus la dernière : recharger la négociation. */
    NEGOTIATION_OFFER_OUTDATED(HttpStatus.CONFLICT),
    /** Date de livraison hors limites. */
    OFFER_INVALID(HttpStatus.BAD_REQUEST),
    /** Commande inexistante ou dont l'appelant n'est pas partie. */
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Action réservée à l'autre partie (ex. l'acheteur qui déclare la livraison). */
    ORDER_NOT_ALLOWED(HttpStatus.FORBIDDEN),
    /** Changement impossible depuis le statut actuel. */
    ORDER_STATUS_CONFLICT(HttpStatus.CONFLICT);

    private final HttpStatus status;

    TradeErrorCode(HttpStatus status) {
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
