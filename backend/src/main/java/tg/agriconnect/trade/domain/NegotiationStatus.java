package tg.agriconnect.trade.domain;

/** {@code OPEN} → {@code AGREED} (offre acceptée, commande créée), {@code BROKEN} ou {@code EXPIRED}. */
public enum NegotiationStatus {
    OPEN,
    AGREED,
    BROKEN,
    EXPIRED
}
