package tg.agriconnect.moderation.infrastructure;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.moderation.domain.Dispute;
import tg.agriconnect.moderation.domain.DisputeStatus;

public interface DisputeRepository extends JpaRepository<Dispute, UUID> {

    boolean existsByOrderIdAndStatus(UUID orderId, DisputeStatus status);

    @Query("SELECT d FROM Dispute d WHERE (d.openedBy = :userId OR d.againstId = :userId)")
    Page<Dispute> findForParty(UUID userId, Pageable pageable);

    @Query("SELECT d FROM Dispute d WHERE (:status IS NULL OR d.status = :status)")
    Page<Dispute> search(DisputeStatus status, Pageable pageable);
}
