package tg.agriconnect.storage.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.storage.domain.Media;
import tg.agriconnect.storage.domain.MediaStatus;

public interface MediaRepository extends JpaRepository<Media, UUID> {

    List<Media> findByIdIn(Collection<UUID> ids);

    List<Media> findTop200ByStatusAndCreatedAtBefore(MediaStatus status, Instant before);
}
