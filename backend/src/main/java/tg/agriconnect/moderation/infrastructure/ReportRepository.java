package tg.agriconnect.moderation.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.moderation.domain.Report;
import tg.agriconnect.moderation.domain.ReportStatus;
import tg.agriconnect.moderation.domain.ReportTargetType;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
            UUID reporterId, ReportTargetType targetType, UUID targetId, ReportStatus status);

    /** File de l'équipe ; filtres facultatifs. */
    @Query("SELECT r FROM Report r WHERE (:status IS NULL OR r.status = :status)"
            + " AND (:targetType IS NULL OR r.targetType = :targetType)")
    Page<Report> search(ReportStatus status, ReportTargetType targetType, Pageable pageable);

    List<Report> findByTargetTypeAndTargetIdAndStatus(ReportTargetType targetType, UUID targetId, ReportStatus status);

    long countByTargetTypeAndTargetId(ReportTargetType targetType, UUID targetId);
}
