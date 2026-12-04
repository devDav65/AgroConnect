package tg.agriconnect.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.error.BusinessException;

/**
 * Litige sur une commande (ADR 0012, décision 6) : médiation par le support, clos avec une
 * conclusion. AgriConnect ne détient pas de fonds : aucun remboursement par la plateforme.
 */
@Entity
@Table(name = "disputes")
public class Dispute extends BaseEntity {

    public static final int TEXT_MAX_LENGTH = 1000;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "opened_by", nullable = false, updatable = false)
    private UUID openedBy;

    @Column(name = "against_id", nullable = false, updatable = false)
    private UUID againstId;

    @Column(name = "description", nullable = false, updatable = false, length = TEXT_MAX_LENGTH)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private DisputeStatus status;

    @Column(name = "conclusion", length = TEXT_MAX_LENGTH)
    private String conclusion;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by")
    private UUID closedBy;

    protected Dispute() {}

    public Dispute(UUID orderId, UUID openedBy, UUID againstId, String description) {
        this.orderId = Objects.requireNonNull(orderId, "orderId");
        this.openedBy = Objects.requireNonNull(openedBy, "openedBy");
        this.againstId = Objects.requireNonNull(againstId, "againstId");
        this.description = text(description, 10);
        this.status = DisputeStatus.OPEN;
    }

    /** Clôture : {@code RESOLVED} (accord trouvé) ou {@code REJECTED} (non fondé), avec une conclusion. */
    public void close(DisputeStatus outcome, String conclusion, UUID agent, Instant now) {
        if (outcome == DisputeStatus.OPEN) {
            throw new IllegalArgumentException("Issue attendue : RESOLVED ou REJECTED");
        }
        if (status != DisputeStatus.OPEN) {
            throw new BusinessException(ModerationErrorCode.DISPUTE_ALREADY_CLOSED, "Litige déjà clos");
        }
        this.conclusion = text(conclusion, 3);
        this.status = outcome;
        this.closedBy = Objects.requireNonNull(agent, "agent");
        this.closedAt = now;
    }

    private static String text(String value, int min) {
        String text = value == null ? "" : value.strip();
        if (text.length() < min || text.length() > TEXT_MAX_LENGTH) {
            throw new IllegalArgumentException("Texte de " + min + " à " + TEXT_MAX_LENGTH + " caractères");
        }
        return text;
    }

    public boolean isParty(UUID userId) {
        return openedBy.equals(userId) || againstId.equals(userId);
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getOpenedBy() {
        return openedBy;
    }

    public UUID getAgainstId() {
        return againstId;
    }

    public String getDescription() {
        return description;
    }

    public DisputeStatus getStatus() {
        return status;
    }

    public String getConclusion() {
        return conclusion;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public UUID getClosedBy() {
        return closedBy;
    }
}
