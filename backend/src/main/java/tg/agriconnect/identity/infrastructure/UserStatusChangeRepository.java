package tg.agriconnect.identity.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.identity.domain.UserStatusChange;

public interface UserStatusChangeRepository extends JpaRepository<UserStatusChange, UUID> {

    List<UserStatusChange> findTop20ByUserIdOrderByChangedAtDesc(UUID userId);
}
