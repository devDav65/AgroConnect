package tg.agriconnect.trade.domain;

/**
 * {@code CONFIRMED} → {@code DELIVERED} (vendeur) → {@code RECEIVED} (acheteur) → {@code COMPLETED}
 * (reçue et paiement confirmé) ; {@code CANCELLED} tant que rien n'est livré.
 */
public enum OrderStatus {
    CONFIRMED,
    DELIVERED,
    RECEIVED,
    COMPLETED,
    CANCELLED
}
