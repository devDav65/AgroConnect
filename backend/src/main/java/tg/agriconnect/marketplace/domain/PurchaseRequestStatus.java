package tg.agriconnect.marketplace.domain;

/**
 * Statuts d'une demande d'achat (ADR 0009). Demande ciblée : {@code PENDING} → {@code ACCEPTED},
 * {@code DECLINED}, {@code CANCELLED} ou {@code EXPIRED}. Besoin ouvert : {@code OPEN} →
 * {@code CLOSED} ou {@code EXPIRED}.
 */
public enum PurchaseRequestStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    CANCELLED,
    OPEN,
    CLOSED,
    EXPIRED
}
