package tg.agriconnect.trade.domain;

/** Événement de l'historique d'une commande. */
public enum OrderEvent {
    CONFIRMED,
    DELIVERED,
    RECEIVED,
    PAYMENT_DECLARED,
    PAYMENT_CONFIRMED,
    CANCELLED
}
