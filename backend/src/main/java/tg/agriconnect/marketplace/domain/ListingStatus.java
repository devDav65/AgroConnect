package tg.agriconnect.marketplace.domain;

public enum ListingStatus {
    /** Visible dans la recherche publique. */
    PUBLISHED,
    /** Masquée par le vendeur, reprise possible. */
    PAUSED,
    /** Clôturée par le vendeur (vendue ou retirée) : définitif. */
    CLOSED,
    /** Date de disponibilité dépassée : le vendeur peut la prolonger puis la reprendre. */
    EXPIRED
}
