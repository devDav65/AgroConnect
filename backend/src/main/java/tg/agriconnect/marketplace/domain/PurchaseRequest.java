package tg.agriconnect.marketplace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.common.error.BusinessException;

/**
 * Demande d'achat (ADR 0009) : demande ciblée vers le vendeur d'une annonce, ou besoin ouvert. Le
 * prix proposé (facultatif) est un prix par unité en FCFA entiers, distinct du prix demandé de
 * l'annonce.
 */
@Entity
@Table(name = "purchase_requests")
public class PurchaseRequest extends BaseEntity {

    /** Sans date souhaitée, une demande expire après 30 jours. */
    public static final Duration DEFAULT_LIFETIME = Duration.ofDays(30);
    /** Date souhaitée : au plus un an après aujourd'hui. */
    public static final int MAX_HORIZON_DAYS = 366;

    public static final int MESSAGE_MAX_LENGTH = 500;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16, updatable = false)
    private PurchaseRequestKind kind;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "listing_id", updatable = false)
    private UUID listingId;

    @Column(name = "seller_id", updatable = false)
    private UUID sellerId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3, updatable = false)
    private BigDecimal quantity;

    @Column(name = "unit_code", nullable = false, length = 32, updatable = false)
    private String unitCode;

    @Column(name = "quantity_base", precision = 20, scale = 3, updatable = false)
    private BigDecimal quantityBase;

    @Column(name = "proposed_price_xof", updatable = false)
    private Long proposedPriceXof;

    @Column(name = "needed_by", updatable = false)
    private LocalDate neededBy;

    @Column(name = "region_code", length = 32, updatable = false)
    private String regionCode;

    @Column(name = "message", length = MESSAGE_MAX_LENGTH, updatable = false)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PurchaseRequestStatus status;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    protected PurchaseRequest() {}

    /** Contenu commun aux deux formes, déjà validé par le service (catalogue, dates). */
    public record Terms(
            UUID productId,
            BigDecimal quantity,
            String unitCode,
            BigDecimal kgFactor,
            Long proposedPriceXof,
            LocalDate neededBy,
            String regionCode,
            String message) {

        public Terms {
            Objects.requireNonNull(productId, "productId");
            Objects.requireNonNull(quantity, "quantity");
            Objects.requireNonNull(unitCode, "unitCode");
        }
    }

    /** Demande adressée au vendeur d'une annonce publiée. */
    public static PurchaseRequest targeted(
            UUID id, UUID buyerId, UUID listingId, UUID sellerId, Terms terms, Instant now) {
        Objects.requireNonNull(listingId, "listingId");
        Objects.requireNonNull(sellerId, "sellerId");
        if (sellerId.equals(buyerId)) {
            throw new IllegalArgumentException("Acheteur et vendeur identiques");
        }
        PurchaseRequest request = new PurchaseRequest(id, PurchaseRequestKind.TARGETED, buyerId, terms, now);
        request.listingId = listingId;
        request.sellerId = sellerId;
        request.status = PurchaseRequestStatus.PENDING;
        return request;
    }

    /** Besoin publié par un acheteur, visible des producteurs. */
    public static PurchaseRequest open(UUID id, UUID buyerId, Terms terms, Instant now) {
        Objects.requireNonNull(terms.regionCode(), "regionCode");
        PurchaseRequest request = new PurchaseRequest(id, PurchaseRequestKind.OPEN, buyerId, terms, now);
        request.status = PurchaseRequestStatus.OPEN;
        return request;
    }

    private PurchaseRequest(UUID id, PurchaseRequestKind kind, UUID buyerId, Terms terms, Instant now) {
        super(id != null ? id : UuidV7.randomUuid());
        this.kind = kind;
        this.buyerId = Objects.requireNonNull(buyerId, "buyerId");
        this.productId = terms.productId();
        this.quantity = terms.quantity();
        this.unitCode = terms.unitCode();
        this.quantityBase = terms.kgFactor() == null
                ? null
                : terms.quantity().multiply(terms.kgFactor()).setScale(3, RoundingMode.HALF_UP);
        this.proposedPriceXof = terms.proposedPriceXof();
        this.neededBy = terms.neededBy();
        this.regionCode = terms.regionCode();
        this.message = terms.message();
        this.expiresAt = expiry(terms.neededBy(), now);
    }

    /** Fin du jour souhaité (UTC, heure de Lomé), sinon 30 jours après la création. */
    static Instant expiry(LocalDate neededBy, Instant now) {
        return neededBy == null
                ? now.plus(DEFAULT_LIFETIME)
                : neededBy.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /** Le vendeur accepte une demande ciblée en attente. */
    public PurchaseRequestStatus accept() {
        return transition(PurchaseRequestKind.TARGETED, PurchaseRequestStatus.PENDING, PurchaseRequestStatus.ACCEPTED);
    }

    /** Le vendeur refuse une demande ciblée en attente. */
    public PurchaseRequestStatus decline() {
        return transition(PurchaseRequestKind.TARGETED, PurchaseRequestStatus.PENDING, PurchaseRequestStatus.DECLINED);
    }

    /** L'acheteur retire sa demande : annulée (ciblée en attente) ou close (besoin ouvert). */
    public PurchaseRequestStatus cancel() {
        return kind == PurchaseRequestKind.TARGETED
                ? transition(kind, PurchaseRequestStatus.PENDING, PurchaseRequestStatus.CANCELLED)
                : transition(kind, PurchaseRequestStatus.OPEN, PurchaseRequestStatus.CLOSED);
    }

    /** Expiration planifiée ; sans effet si la demande n'est plus active. */
    public boolean expireIfDue(Instant now) {
        if (isActive() && !expiresAt.isAfter(now)) {
            status = PurchaseRequestStatus.EXPIRED;
            return true;
        }
        return false;
    }

    public boolean isActive() {
        return status == PurchaseRequestStatus.PENDING || status == PurchaseRequestStatus.OPEN;
    }

    private PurchaseRequestStatus transition(
            PurchaseRequestKind expectedKind, PurchaseRequestStatus expected, PurchaseRequestStatus target) {
        if (kind != expectedKind || status != expected) {
            throw new BusinessException(
                    MarketplaceErrorCode.PURCHASE_REQUEST_STATUS_CONFLICT, "Statut actuel : " + status);
        }
        status = target;
        return expected;
    }

    public PurchaseRequestKind getKind() {
        return kind;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getProductId() {
        return productId;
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

    public Long getProposedPriceXof() {
        return proposedPriceXof;
    }

    public LocalDate getNeededBy() {
        return neededBy;
    }

    public String getRegionCode() {
        return regionCode;
    }

    public String getMessage() {
        return message;
    }

    public PurchaseRequestStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
