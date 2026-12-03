package tg.agriconnect.trade.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.trade.domain.OrderStatusChange;

public interface OrderStatusChangeRepository extends JpaRepository<OrderStatusChange, UUID> {

    List<OrderStatusChange> findByOrderIdOrderByChangedAt(UUID orderId);
}
