package tg.agriconnect.moderation.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.CatalogLookup;
import tg.agriconnect.catalog.CatalogLookup.ProductRef;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.moderation.domain.ModerationErrorCode;
import tg.agriconnect.moderation.domain.Rating;
import tg.agriconnect.moderation.infrastructure.RatingRepository;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.trade.TradeLookup;
import tg.agriconnect.trade.TradeLookup.OrderFacts;

/**
 * Évaluations à l'aveugle (ADR 0012, décision 5) : chaque partie d'une commande terminée évalue
 * l'autre une fois, dans les 14 jours ; l'évaluation reste cachée jusqu'à ce que les deux aient
 * évalué, ou jusqu'à la fin de ce délai.
 */
@Service
public class RatingService {

    public static final Duration WINDOW = Duration.ofDays(14);

    private static final Logger log = LoggerFactory.getLogger(RatingService.class);

    /** Évaluation visible : la sienne toujours, celle de l'autre une fois publiée. */
    public record RatingView(int stars, String comment, Instant createdAt, Instant publishedAt) {}

    /**
     * @param canRate commande terminée, pas encore évaluée par le lecteur, délai non dépassé
     * @param rateUntil fin du délai (commande terminée seulement)
     * @param theirs évaluation reçue de l'autre partie, seulement une fois publiée
     */
    public record OrderRatings(boolean canRate, Instant rateUntil, RatingView mine, RatingView theirs) {}

    public record ReceivedRating(UUID id, String raterName, int stars, String comment, Instant publishedAt) {}

    /** {@code average} arrondie au dixième ; absente sans évaluation publiée. */
    public record RatingSummary(long count, BigDecimal average, PageResponse<ReceivedRating> page) {}

    private final RatingRepository ratings;
    private final TradeLookup trade;
    private final PublicProfiles profiles;
    private final CatalogLookup catalog;
    private final ApplicationEventPublisher events;

    RatingService(
            RatingRepository ratings,
            TradeLookup trade,
            PublicProfiles profiles,
            CatalogLookup catalog,
            ApplicationEventPublisher events) {
        this.ratings = ratings;
        this.trade = trade;
        this.profiles = profiles;
        this.catalog = catalog;
        this.events = events;
    }

    /**
     * @throws BusinessException {@code 404 ORDER_NOT_FOUND} (pas partie), {@code RATING_NOT_ALLOWED},
     *     {@code RATING_ALREADY_EXISTS}
     */
    @Transactional
    public OrderRatings rate(UUID rater, UUID orderId, int stars, String comment) {
        OrderFacts order = trade.orderFor(rater, orderId);
        Instant now = Instant.now();
        if (!open(order, now)) {
            throw new BusinessException(ModerationErrorCode.RATING_NOT_ALLOWED, "Évaluation impossible");
        }
        if (ratings.existsByOrderIdAndRaterId(orderId, rater)) {
            throw alreadyExists();
        }
        Rating rating = new Rating(orderId, rater, order.otherParty(rater), stars, comment, order.endedAt());
        try {
            ratings.saveAndFlush(rating);
        } catch (DataIntegrityViolationException e) {
            throw alreadyExists();
        }
        List<Rating> both = ratings.findByOrderId(orderId);
        if (both.size() == 2) {
            both.forEach(r -> {
                r.publish(now);
                notify(r.getRatedId(), NotificationType.RATING_PUBLISHED, order, null);
            });
            ratings.flush();
        } else {
            PublicProfile me = profiles.of(Set.of(rater)).get(rater);
            notify(rating.getRatedId(), NotificationType.RATING_RECEIVED, order, me != null ? me.displayName() : null);
        }
        return forOrder(rater, orderId);
    }

    @Transactional(readOnly = true)
    public OrderRatings forOrder(UUID viewer, UUID orderId) {
        OrderFacts order = trade.orderFor(viewer, orderId);
        List<Rating> found = ratings.findByOrderId(orderId);
        Optional<Rating> mine =
                found.stream().filter(r -> r.getRaterId().equals(viewer)).findFirst();
        Optional<Rating> theirs = found.stream()
                .filter(r -> r.getRatedId().equals(viewer) && r.isPublished())
                .findFirst();
        return new OrderRatings(
                mine.isEmpty() && open(order, Instant.now()),
                order.completed() && order.endedAt() != null ? order.endedAt().plus(WINDOW) : null,
                mine.map(RatingService::view).orElse(null),
                theirs.map(RatingService::view).orElse(null));
    }

    /** Évaluations publiées reçues par un utilisateur, les plus récentes d'abord. */
    @Transactional(readOnly = true)
    public RatingSummary received(UUID userId, PageQuery query) {
        profiles.requireUserAccount(userId);
        Object[] summary = ratings.summary(userId).getFirst();
        long count = ((Number) summary[0]).longValue();
        BigDecimal average = summary[1] == null
                ? null
                : BigDecimal.valueOf(((Number) summary[1]).doubleValue()).setScale(1, RoundingMode.HALF_UP);
        Page<Rating> page = ratings.findByRatedIdAndPublishedAtIsNotNull(
                userId, PageRequest.of(query.page(), query.size(), Sort.by(Sort.Direction.DESC, "publishedAt")));
        Map<UUID, PublicProfile> raters =
                profiles.of(page.getContent().stream().map(Rating::getRaterId).collect(Collectors.toSet()));
        List<ReceivedRating> items = page.getContent().stream()
                .map(r -> {
                    PublicProfile rater = raters.get(r.getRaterId());
                    return new ReceivedRating(
                            r.getId(),
                            rater != null ? rater.displayName() : null,
                            r.getStars(),
                            r.getComment(),
                            r.getPublishedAt());
                })
                .toList();
        return new RatingSummary(count, average, PageResponse.of(items, query, page.getTotalElements()));
    }

    /** Publie les évaluations dont le délai de 14 jours est écoulé. */
    @Scheduled(initialDelayString = "PT14M", fixedDelayString = "PT1H")
    @Transactional
    public int publishDue() {
        Instant now = Instant.now();
        List<Rating> due = ratings.findTop200ByPublishedAtIsNullAndOrderEndedAtBefore(now.minus(WINDOW));
        for (Rating rating : due) {
            rating.publish(now);
            trade.order(rating.getOrderId())
                    .ifPresent(order -> notify(rating.getRatedId(), NotificationType.RATING_PUBLISHED, order, null));
        }
        if (!due.isEmpty()) {
            log.info("Évaluations publiées après délai : {}", due.size());
        }
        return due.size();
    }

    private static boolean open(OrderFacts order, Instant now) {
        return order.completed()
                && order.endedAt() != null
                && now.isBefore(order.endedAt().plus(WINDOW));
    }

    private void notify(UUID recipient, NotificationType type, OrderFacts order, String actorName) {
        ProductRef product = catalog.productsById(Set.of(order.productId())).get(order.productId());
        events.publishEvent(new NotificationRequested(
                recipient,
                type,
                NotificationSubject.ORDER,
                order.id(),
                product != null ? product.code() : null,
                actorName));
    }

    private static RatingView view(Rating rating) {
        return new RatingView(rating.getStars(), rating.getComment(), rating.getCreatedAt(), rating.getPublishedAt());
    }

    private static BusinessException alreadyExists() {
        return new BusinessException(ModerationErrorCode.RATING_ALREADY_EXISTS, "Commande déjà évaluée");
    }
}
