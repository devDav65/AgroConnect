package tg.agriconnect.moderation.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.moderation.domain.Rating;

public interface RatingRepository extends JpaRepository<Rating, UUID> {

    List<Rating> findByOrderId(UUID orderId);

    boolean existsByOrderIdAndRaterId(UUID orderId, UUID raterId);

    Page<Rating> findByRatedIdAndPublishedAtIsNotNull(UUID ratedId, Pageable pageable);

    /** [nombre, moyenne] des évaluations publiées reçues. */
    @Query("SELECT count(r), avg(r.stars) FROM Rating r WHERE r.ratedId = :ratedId AND r.publishedAt IS NOT NULL")
    List<Object[]> summary(UUID ratedId);

    List<Rating> findTop200ByPublishedAtIsNullAndOrderEndedAtBefore(Instant before);
}
