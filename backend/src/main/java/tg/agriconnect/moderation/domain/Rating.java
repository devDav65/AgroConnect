package tg.agriconnect.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;

/**
 * Évaluation d'une commande terminée par une partie (ADR 0012, décision 5) : non modifiable,
 * cachée jusqu'à sa publication (les deux parties ont évalué, ou 14 jours après la fin).
 */
@Entity
@Table(name = "ratings")
public class Rating extends BaseEntity {

    public static final int COMMENT_MAX_LENGTH = 300;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "rater_id", nullable = false, updatable = false)
    private UUID raterId;

    @Column(name = "rated_id", nullable = false, updatable = false)
    private UUID ratedId;

    @Column(name = "stars", nullable = false, updatable = false)
    private short stars;

    @Column(name = "comment", updatable = false, length = COMMENT_MAX_LENGTH)
    private String comment;

    @Column(name = "order_ended_at", nullable = false, updatable = false)
    private Instant orderEndedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected Rating() {}

    public Rating(UUID orderId, UUID raterId, UUID ratedId, int stars, String comment, Instant orderEndedAt) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("1 à 5 étoiles");
        }
        this.orderId = Objects.requireNonNull(orderId, "orderId");
        this.raterId = Objects.requireNonNull(raterId, "raterId");
        this.ratedId = Objects.requireNonNull(ratedId, "ratedId");
        this.stars = (short) stars;
        String text = comment == null ? null : comment.strip();
        this.comment = text == null || text.isEmpty() ? null : text;
        this.orderEndedAt = Objects.requireNonNull(orderEndedAt, "orderEndedAt");
    }

    /** Publication ; sans effet si elle est déjà publiée. */
    public boolean publish(Instant now) {
        if (publishedAt != null) {
            return false;
        }
        publishedAt = now;
        return true;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getRaterId() {
        return raterId;
    }

    public UUID getRatedId() {
        return ratedId;
    }

    public int getStars() {
        return stars;
    }

    public String getComment() {
        return comment;
    }

    public Instant getOrderEndedAt() {
        return orderEndedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public boolean isPublished() {
        return publishedAt != null;
    }
}
