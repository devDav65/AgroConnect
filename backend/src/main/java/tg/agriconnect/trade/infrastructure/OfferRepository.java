package tg.agriconnect.trade.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.trade.domain.Offer;

public interface OfferRepository extends JpaRepository<Offer, UUID> {

    List<Offer> findByNegotiationIdOrderBySequence(UUID negotiationId);

    List<Offer> findByIdIn(Collection<UUID> ids);
}
