package tg.agriconnect.trade.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.common.error.BusinessException;

/**
 * Négociation entre l'acheteur d'une demande et le vendeur d'une annonce (ADR 0010). Les offres
 * alternent ; accepter la dernière offre de l'autre partie conclut la négociation. Une seule
 * transition depuis {@code OPEN} : {@code ended_at} et {@code ended_by} en gardent la trace.
 */
@Entity
@Table(name = "negotiations")
public class Negotiation extends BaseEntity {

    /** Sans nouvelle offre pendant 14 jours, la négociation expire. */
    public static final Duration INACTIVITY_LIMIT = Duration.ofDays(14);

    @Column(name = "purchase_request_id", nullable = false, updatable = false)
    private UUID purchaseRequestId;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "unit_code", nullable = false, length = 32, updatable = false)
    private String unitCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private NegotiationStatus status;

    @Column(name = "last_offer_id")
    private UUID lastOfferId;

    @Column(name = "last_offer_by")
    private UUID lastOfferBy;

    @Column(name = "offer_count", nullable = false)
    private int offerCount;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "ended_by")
    private UUID endedBy;

    protected Negotiation() {}

    /** Parties, demande et annonce déjà vérifiées par le service. */
    public record Parties(
            UUID purchaseRequestId, UUID listingId, UUID buyerId, UUID sellerId, UUID productId, String unitCode) {

        public Parties {
            Objects.requireNonNull(purchaseRequestId, "purchaseRequestId");
            Objects.requireNonNull(listingId, "listingId");
            Objects.requireNonNull(productId, "productId");
            Objects.requireNonNull(unitCode, "unitCode");
            if (Objects.requireNonNull(buyerId, "buyerId").equals(Objects.requireNonNull(sellerId, "sellerId"))) {
                throw new IllegalArgumentException("Acheteur et vendeur identiques");
            }
        }
    }

    public Negotiation(UUID id, Parties parties, Instant now) {
        super(id != null ? id : UuidV7.randomUuid());
        this.purchaseRequestId = parties.purchaseRequestId();
        this.listingId = parties.listingId();
        this.buyerId = parties.buyerId();
        this.sellerId = parties.sellerId();
        this.productId = parties.productId();
        this.unitCode = parties.unitCode();
        this.status = NegotiationStatus.OPEN;
        this.expiresAt = now.plus(INACTIVITY_LIMIT);
    }

    public boolean isParty(UUID userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    /** Nouvelle offre de {@code author} ; repousse l'expiration. */
    public Offer offer(UUID author, OfferTerms terms, BigDecimal kgFactor, Instant now) {
        requireOpen(now);
        requireParty(author);
        if (author.equals(lastOfferBy)) {
            throw new BusinessException(TradeErrorCode.NEGOTIATION_NOT_YOUR_TURN, "En attente de l'autre partie");
        }
        offerCount++;
        Offer offer = new Offer(getId(), offerCount, author, terms, kgFactor, now);
        lastOfferId = offer.getId();
        lastOfferBy = author;
        expiresAt = now.plus(INACTIVITY_LIMIT);
        return offer;
    }

    /** Accepte la dernière offre, qui doit venir de l'autre partie. */
    public void accept(UUID actor, UUID offerId, Instant now) {
        requireOpen(now);
        requireParty(actor);
        if (!Objects.equals(offerId, lastOfferId)) {
            throw new BusinessException(TradeErrorCode.NEGOTIATION_OFFER_OUTDATED, "Une offre plus récente existe");
        }
        if (actor.equals(lastOfferBy)) {
            throw new BusinessException(TradeErrorCode.NEGOTIATION_NOT_YOUR_TURN, "Offre de l'appelant");
        }
        end(NegotiationStatus.AGREED, actor, now);
    }

    /** Rupture par l'une ou l'autre partie. */
    public void breakOff(UUID actor, Instant now) {
        requireOpen(now);
        requireParty(actor);
        end(NegotiationStatus.BROKEN, actor, now);
    }

    /** Expiration planifiée ; sans effet si la négociation n'est plus ouverte ou pas encore échue. */
    public boolean expireIfDue(Instant now) {
        if (status == NegotiationStatus.OPEN && !expiresAt.isAfter(now)) {
            end(NegotiationStatus.EXPIRED, null, now);
            return true;
        }
        return false;
    }

    /** Ouverte et non échue (l'expiration planifiée peut avoir du retard). */
    public boolean isActive(Instant now) {
        return status == NegotiationStatus.OPEN && expiresAt.isAfter(now);
    }

    private void requireOpen(Instant now) {
        if (!isActive(now)) {
            throw new BusinessException(
                    TradeErrorCode.NEGOTIATION_STATUS_CONFLICT,
                    "Négociation terminée : "
                            + (status == NegotiationStatus.OPEN ? NegotiationStatus.EXPIRED : status));
        }
    }

    private void requireParty(UUID userId) {
        if (!isParty(userId)) {
            throw new IllegalArgumentException("Pas une partie");
        }
    }

    private void end(NegotiationStatus target, UUID actor, Instant now) {
        status = target;
        endedAt = now;
        endedBy = actor;
    }

    public UUID getPurchaseRequestId() {
        return purchaseRequestId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getProductId() {
        return productId;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public NegotiationStatus getStatus() {
        return status;
    }

    public UUID getLastOfferId() {
        return lastOfferId;
    }

    public UUID getLastOfferBy() {
        return lastOfferBy;
    }

    public int getOfferCount() {
        return offerCount;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public UUID getEndedBy() {
        return endedBy;
    }
}
