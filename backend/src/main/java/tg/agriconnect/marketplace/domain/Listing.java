package tg.agriconnect.marketplace.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.locationtech.jts.geom.Point;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/** Annonce de vente d'un producteur. Prix demandé par unité, en FCFA entiers. */
@Entity
@Table(name = "listings")
public class Listing extends BaseEntity {

    public static final int REMOVAL_REASON_MAX_LENGTH = 300;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "unit_code", nullable = false, length = 32)
    private String unitCode;

    @Column(name = "quantity_base", precision = 20, scale = 3)
    private BigDecimal quantityBase;

    @Column(name = "price_xof", nullable = false)
    private long priceXof;

    @Column(name = "negotiable", nullable = false)
    private boolean negotiable;

    @Column(name = "available_from", nullable = false)
    private LocalDate availableFrom;

    @Column(name = "available_until")
    private LocalDate availableUntil;

    @Column(name = "region_code", nullable = false, length = 32)
    private String regionCode;

    @Column(name = "locality", length = 100)
    private String locality;

    /** Point exact : jamais renvoyé par l'API publique (ADR 0007). */
    @Column(name = "location", columnDefinition = "geography(Point,4326)")
    private Point location;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ListingStatus status;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Close parce que des commandes ont épuisé la quantité (ADR 0010). */
    @Column(name = "sold_out", nullable = false)
    private boolean soldOut;

    @Column(name = "removal_reason", length = REMOVAL_REASON_MAX_LENGTH)
    private String removalReason;

    @ElementCollection
    @CollectionTable(name = "listing_photos", joinColumns = @JoinColumn(name = "listing_id"))
    @OrderColumn(name = "position")
    @Column(name = "media_id", nullable = false)
    private List<UUID> photoIds = new ArrayList<>();

    protected Listing() {}

    /** Nouvelle annonce publiée ; {@code id} fourni par le client hors ligne, ou généré. */
    public Listing(UUID id, UUID sellerId, ListingTerms terms, Instant now) {
        super(id != null ? id : tg.agriconnect.common.domain.UuidV7.randomUuid());
        this.sellerId = Objects.requireNonNull(sellerId, "sellerId");
        apply(terms, now);
        this.status = ListingStatus.PUBLISHED;
        this.publishedAt = now;
    }

    /** Modification du contenu (pas d'une annonce clôturée). Peut prolonger une annonce expirée. */
    public void update(ListingTerms terms, Instant now) {
        if (status == ListingStatus.CLOSED || status == ListingStatus.REMOVED) {
            throw conflict("Annonce clôturée");
        }
        apply(terms, now);
    }

    private void apply(ListingTerms terms, Instant now) {
        Instant newExpiry = terms.expiresAt(now);
        this.productId = terms.productId();
        this.description = terms.description();
        this.quantity = terms.quantity();
        this.unitCode = terms.unitCode();
        this.quantityBase = terms.quantityBase();
        this.priceXof = terms.priceXof();
        this.negotiable = terms.negotiable();
        this.availableFrom = terms.availableFrom();
        this.availableUntil = terms.availableUntil();
        this.regionCode = terms.regionCode();
        this.locality = terms.locality();
        this.location = terms.location();
        this.expiresAt = newExpiry;
        this.photoIds.clear();
        this.photoIds.addAll(terms.photoIds());
    }

    public ListingStatus pause() {
        return transition(ListingStatus.PUBLISHED, ListingStatus.PAUSED);
    }

    /** Reprise d'une annonce en pause ou expirée (après prolongation). */
    public ListingStatus resume(Instant now) {
        if (status != ListingStatus.PAUSED && status != ListingStatus.EXPIRED) {
            throw conflict("Seule une annonce en pause ou expirée peut être reprise");
        }
        if (!expiresAt.isAfter(now)) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_EXPIRED, "Disponibilité dépassée");
        }
        ListingStatus from = status;
        status = ListingStatus.PUBLISHED;
        if (from == ListingStatus.EXPIRED) {
            publishedAt = now;
        }
        return from;
    }

    public ListingStatus close() {
        if (status == ListingStatus.CLOSED || status == ListingStatus.REMOVED) {
            throw conflict("Annonce déjà clôturée");
        }
        ListingStatus from = status;
        status = ListingStatus.CLOSED;
        return from;
    }

    /** Expiration planifiée ; sans effet si l'annonce n'est plus active. */
    public boolean expireIfDue(Instant now) {
        if ((status == ListingStatus.PUBLISHED || status == ListingStatus.PAUSED) && !expiresAt.isAfter(now)) {
            status = ListingStatus.EXPIRED;
            return true;
        }
        return false;
    }

    /**
     * Réserve {@code reserved} pour une commande confirmée. À 0, l'annonce est close comme épuisée.
     *
     * @return le statut avant la réservation
     */
    public ListingStatus reserve(BigDecimal reserved, BigDecimal kgFactor) {
        if (!isPublished()) {
            throw new BusinessException(MarketplaceErrorCode.LISTING_UNAVAILABLE, "Annonce indisponible");
        }
        if (quantity.compareTo(reserved) < 0) {
            throw new BusinessException(MarketplaceErrorCode.STOCK_INSUFFICIENT, "Quantité insuffisante");
        }
        ListingStatus from = status;
        setQuantity(quantity.subtract(reserved), kgFactor);
        if (quantity.signum() == 0) {
            status = ListingStatus.CLOSED;
            soldOut = true;
        }
        return from;
    }

    /**
     * Rend la quantité d'une commande annulée. Une annonce close parce qu'épuisée est republiée si
     * elle n'est ni supprimée ni échue.
     *
     * @return le statut avant la restitution
     */
    public ListingStatus release(BigDecimal released, BigDecimal kgFactor, Instant now) {
        ListingStatus from = status;
        setQuantity(quantity.add(released), kgFactor);
        if (soldOut && status == ListingStatus.CLOSED && deletedAt == null && expiresAt.isAfter(now)) {
            status = ListingStatus.PUBLISHED;
        }
        soldOut = false;
        return from;
    }

    private void setQuantity(BigDecimal value, BigDecimal kgFactor) {
        this.quantity = value.setScale(ListingTerms.QUANTITY_SCALE, java.math.RoundingMode.UNNECESSARY);
        this.quantityBase = kgFactor == null
                ? null
                : value.multiply(kgFactor).setScale(ListingTerms.QUANTITY_SCALE, java.math.RoundingMode.HALF_UP);
    }

    /**
     * Retrait par la modération (ADR 0012) : définitif, quel que soit le statut.
     *
     * @return le statut avant le retrait
     */
    public ListingStatus remove(String reason) {
        String text = reason == null ? "" : reason.strip();
        if (text.length() < 3 || text.length() > REMOVAL_REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("Motif de 3 à 300 caractères");
        }
        if (status == ListingStatus.REMOVED) {
            throw conflict("Annonce déjà retirée");
        }
        ListingStatus from = status;
        status = ListingStatus.REMOVED;
        removalReason = text;
        soldOut = false;
        return from;
    }

    public String getRemovalReason() {
        return removalReason;
    }

    public boolean isSoldOut() {
        return soldOut;
    }

    public void markDeleted(Instant now) {
        this.deletedAt = now;
    }

    private ListingStatus transition(ListingStatus expected, ListingStatus target) {
        if (status != expected) {
            throw conflict("Statut actuel : " + status);
        }
        status = target;
        return expected;
    }

    private static BusinessException conflict(String message) {
        return new BusinessException(MarketplaceErrorCode.LISTING_STATUS_CONFLICT, message);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isPublished() {
        return status == ListingStatus.PUBLISHED && deletedAt == null;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getProductId() {
        return productId;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public BigDecimal getQuantityBase() {
        return quantityBase;
    }

    public long getPriceXof() {
        return priceXof;
    }

    public boolean isNegotiable() {
        return negotiable;
    }

    public LocalDate getAvailableFrom() {
        return availableFrom;
    }

    public LocalDate getAvailableUntil() {
        return availableUntil;
    }

    public String getRegionCode() {
        return regionCode;
    }

    public String getLocality() {
        return locality;
    }

    public Point getLocation() {
        return location;
    }

    public ListingStatus getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public List<UUID> getPhotoIds() {
        return List.copyOf(photoIds);
    }
}
