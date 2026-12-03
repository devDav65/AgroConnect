package tg.agriconnect.identity.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.identity.domain.AdminMfa;

public interface AdminMfaRepository extends JpaRepository<AdminMfa, UUID> {

    Optional<AdminMfa> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    void deleteByUserId(UUID userId);
}
