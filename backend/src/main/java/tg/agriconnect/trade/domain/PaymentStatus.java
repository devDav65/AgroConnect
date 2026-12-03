package tg.agriconnect.trade.domain;

/** Paiement hors plateforme : {@code NONE} → {@code DECLARED} (acheteur) → {@code CONFIRMED} (vendeur). */
public enum PaymentStatus {
    NONE,
    DECLARED,
    CONFIRMED
}
