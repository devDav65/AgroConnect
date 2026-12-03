package tg.agriconnect.trade.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import tg.agriconnect.common.domain.UuidV7;

/** Offre d'une partie : prix proposé par unité pendant la négociation. Immuable. */
@Entity
@Table(name = "offers")
public class Offer {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "negotiation_id", nullable = false, updatable = false)
    private UUID negotiationId;

    @Column(name = "sequence", nullable = false, updatable = false)
    private int sequence;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3, updatable = false)
    private BigDecimal quantity;

    @Column(name = "quantity_base", precision = 20, scale = 3, updatable = false)
    private BigDecimal quantityBase;

    @Column(name = "unit_price_xof", nullable = false, updatable = false)
    private long unitPriceXof;

    @Column(name = "delivery_date", updatable = false)
    private LocalDate deliveryDate;

    @Column(name = "note", length = OfferTerms.NOTE_MAX_LENGTH, updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Offer() {}

    Offer(UUID negotiationId, int sequence, UUID authorId, OfferTerms terms, BigDecimal kgFactor, Instant now) {
        this.id = UuidV7.randomUuid();
        this.negotiationId = negotiationId;
        this.sequence = sequence;
        this.authorId = authorId;
        this.quantity = terms.quantity().setScale(3, RoundingMode.UNNECESSARY);
        this.quantityBase =
                kgFactor == null ? null : terms.quantity().multiply(kgFactor).setScale(3, RoundingMode.HALF_UP);
        this.unitPriceXof = terms.unitPriceXof();
        this.deliveryDate = terms.deliveryDate();
        this.note = terms.note();
        this.createdAt = now;
    }

    /** Total de l'offre en FCFA, arrondi au franc le plus proche. */
    public long totalXof() {
        return quantity.multiply(BigDecimal.valueOf(unitPriceXof))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    public UUID getId() {
        return id;
    }

    public UUID getNegotiationId() {
        return negotiationId;
    }

    public int getSequence() {
        return sequence;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getQuantityBase() {
        return quantityBase;
    }

    public long getUnitPriceXof() {
        return unitPriceXof;
    }

    public LocalDate getDeliveryDate() {
        return deliveryDate;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
