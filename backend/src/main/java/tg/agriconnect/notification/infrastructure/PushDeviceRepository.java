package tg.agriconnect.notification.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.notification.domain.PushDevice;

public interface PushDeviceRepository extends JpaRepository<PushDevice, UUID> {

    Optional<PushDevice> findBySessionId(UUID sessionId);

    Optional<PushDevice> findByToken(String token);

    List<PushDevice> findByUserId(UUID userId);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.userId = :userId AND d.sessionId = :sessionId")
    int deleteByUserIdAndSessionId(UUID userId, UUID sessionId);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.token IN :tokens")
    int deleteByTokenIn(Collection<String> tokens);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.sessionId IN :sessionIds")
    int deleteBySessionIdIn(Collection<UUID> sessionIds);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.lastSeenAt < :before")
    int deleteLastSeenBefore(Instant before);
}
