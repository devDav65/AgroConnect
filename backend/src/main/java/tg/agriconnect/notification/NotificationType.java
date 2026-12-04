package tg.agriconnect.notification;

/** Types de notification in-app (ADR 0011). Le texte affiché est traduit par les clients. */
public enum NotificationType {
    PURCHASE_REQUEST_RECEIVED,
    PURCHASE_REQUEST_ACCEPTED,
    PURCHASE_REQUEST_DECLINED,
    OFFER_RECEIVED,
    NEGOTIATION_AGREED,
    NEGOTIATION_BROKEN,
    ORDER_DELIVERED,
    ORDER_RECEIVED,
    PAYMENT_DECLARED,
    PAYMENT_CONFIRMED,
    ORDER_CANCELLED,
    MESSAGE_RECEIVED,
    VERIFICATION_APPROVED,
    VERIFICATION_REJECTED
}
