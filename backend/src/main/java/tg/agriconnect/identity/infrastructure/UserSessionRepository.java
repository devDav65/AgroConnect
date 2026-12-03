package tg.agriconnect.identity.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.identity.domain.UserSession;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    /** Contrôle de propriété : une session d'un autre utilisateur n'est jamais trouvée. */
    Optional<UserSession> findByIdAndUserId(UUID id, UUID userId);

    List<UserSession> findByUserIdAndRevokedAtIsNullOrderByLastUsedAtDesc(UUID userId);
}
