package tg.agriconnect.identity.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.identity.domain.AdminBackupCode;

public interface AdminBackupCodeRepository extends JpaRepository<AdminBackupCode, UUID> {

    List<AdminBackupCode> findByUserIdAndUsedAtIsNull(UUID userId);

    long countByUserIdAndUsedAtIsNull(UUID userId);

    void deleteByUserId(UUID userId);
}
