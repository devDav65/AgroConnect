package tg.agriconnect.trade.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.trade.domain.OrderStatus;
import tg.agriconnect.trade.domain.OrderStatusChange;

public interface OrderStatusChangeRepository extends JpaRepository<OrderStatusChange, UUID> {

    List<OrderStatusChange> findByOrderIdOrderByChangedAt(UUID orderId);

    /** Date à laquelle la commande a pris ce statut (fin : COMPLETED ou CANCELLED). */
    @Query("SELECT min(c.changedAt) FROM OrderStatusChange c WHERE c.orderId = :orderId AND c.status = :status")
    Instant reachedAt(UUID orderId, OrderStatus status);
}
