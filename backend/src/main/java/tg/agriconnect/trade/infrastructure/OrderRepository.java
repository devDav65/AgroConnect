package tg.agriconnect.trade.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.trade.domain.Order;
import tg.agriconnect.trade.domain.OrderStatus;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    List<Order> findByNegotiationIdIn(Collection<UUID> negotiationIds);

    Page<Order> findByBuyerId(UUID buyerId, Pageable pageable);

    Page<Order> findByBuyerIdAndStatus(UUID buyerId, OrderStatus status, Pageable pageable);

    Page<Order> findBySellerId(UUID sellerId, Pageable pageable);

    Page<Order> findBySellerIdAndStatus(UUID sellerId, OrderStatus status, Pageable pageable);
}
