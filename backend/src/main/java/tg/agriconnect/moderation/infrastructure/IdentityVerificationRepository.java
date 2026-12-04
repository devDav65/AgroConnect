package tg.agriconnect.moderation.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.moderation.domain.IdentityVerification;

public interface IdentityVerificationRepository extends JpaRepository<IdentityVerification, UUID> {

    Optional<IdentityVerification> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

    boolean existsByUserIdAndStatus(UUID userId, IdentityVerification.Status status);

    Page<IdentityVerification> findByStatus(IdentityVerification.Status status, Pageable pageable);

    List<IdentityVerification> findTop100ByDecidedAtBeforeAndDocumentsPurgedAtIsNull(Instant before);
}
